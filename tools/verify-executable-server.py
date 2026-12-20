#!/usr/bin/env python3
"""Boot a relocated java -jar distribution, then restart its saved world."""
import argparse
import difflib
import hashlib
import io
import json
import os
from pathlib import Path
import re
import shutil
import socket
import struct
import subprocess
import tempfile
import threading
import time
import uuid
import zipfile
import zlib

ROOT = Path(__file__).resolve().parent.parent

# These PLAY packet IDs follow the registration order in the locked
# net.minecraft.network.NetworkState class for Minecraft 1.20.1 (Yarn build 10).
PLAY_PLAYER_ACTION_C2S = 0x1D
PLAY_PLAYER_INTERACT_BLOCK_C2S = 0x31
PLAY_PLAYER_ACTION_RESPONSE_S2C = 0x06
PLAY_BLOCK_UPDATE_S2C = 0x0A


def meldrite_log_event(line):
    """Read lifecycle/facts from Minecraft logs, retaining older distribution support."""
    line = re.sub(r"\x1b\[[0-9;]*m", "", line).strip()
    match = re.fullmatch(r"\[\d{2}:\d{2}:\d{2}\] \[[^\]\r\n]+/(?:INFO|WARN|ERROR|DEBUG|TRACE)\]: Meldrite (status|runtime): (.+)", line)
    if match:
        kind, value = match.groups()
        if kind == "status":
            return {"meldrite": kind, "value": value}
        event = {"meldrite": kind}
        for field in value.split():
            key, separator, value = field.partition("=")
            if not separator:
                continue
            if key == "javaFeature":
                try:
                    value = int(value)
                except ValueError:
                    return None
            event[key] = value
        return event
    marker = line.find('{"meldrite":')
    if marker >= 0:
        try:
            event = json.loads(line[marker:])
            if event.get("meldrite") in ("status", "runtime"):
                return event
        except (ValueError, AttributeError):
            pass
    return None


def varint(value):
    result = bytearray()
    while True:
        byte = value & 127
        value >>= 7
        result.append(byte | (128 if value else 0))
        if not value:
            return bytes(result)


def read_exact(stream, length):
    result = bytearray()
    while len(result) < length:
        chunk = stream.read(length - len(result))
        if not chunk:
            raise EOFError("Server closed the Minecraft connection")
        result.extend(chunk)
    return bytes(result)


def read_varint(stream):
    value = 0
    for shift in range(0, 35, 7):
        byte = read_exact(stream, 1)[0]
        value |= (byte & 127) << shift
        if not byte & 128:
            return value
    raise ValueError("Invalid Minecraft VarInt")


def pack_block_pos(position):
    x, y, z = position
    packed = ((x & 0x3FFFFFF) << 38) | ((z & 0x3FFFFFF) << 12) | (y & 0xFFF)
    return struct.pack(">Q", packed)


def read_block_pos(stream):
    packed = struct.unpack(">Q", read_exact(stream, 8))[0]
    x = packed >> 38
    y = packed & 0xFFF
    z = (packed >> 12) & 0x3FFFFFF
    if x & 0x2000000:
        x -= 0x4000000
    if y & 0x800:
        y -= 0x1000
    if z & 0x2000000:
        z -= 0x4000000
    return x, y, z


def player_action_packet(action, position, direction, sequence):
    # PlayerActionC2SPacket writes its Action enum, packed BlockPos, direction
    # byte, then sequence VarInt, as confirmed by the locked Yarn class.
    return (varint(PLAY_PLAYER_ACTION_C2S) + varint(action) + pack_block_pos(position)
            + bytes((direction,)) + varint(sequence))


def player_interact_block_packet(hand, position, direction, hit, sequence):
    # PlayerInteractBlockC2SPacket writes Hand, BlockHitResult, sequence.
    # BlockHitResult is packed BlockPos, Direction enum VarInt, three relative
    # float coordinates, and the inside-block boolean.
    return (varint(PLAY_PLAYER_INTERACT_BLOCK_C2S) + varint(hand) + pack_block_pos(position)
            + varint(direction) + struct.pack(">fff?", *hit, False) + varint(sequence))


def validate_interaction_fixture(plugins):
    if plugins is None or not plugins.is_dir():
        raise ValueError("--interaction-probe requires --plugins with the test interaction fixture JAR")
    for jar in sorted(plugins.glob("*.jar")):
        try:
            with zipfile.ZipFile(jar) as archive:
                descriptor = archive.read("plugin.yml").decode("utf-8")
        except (KeyError, OSError, UnicodeDecodeError, zipfile.BadZipFile):
            continue
        if (re.search(r"(?m)^name:\s*MeldriteInteractionProbe\s*$", descriptor)
                and re.search(r"(?m)^main:\s*fixture\.interaction\.InteractionProbePlugin\s*$", descriptor)):
            return jar
    raise ValueError(
        "--interaction-probe could not find plugin.yml for MeldriteInteractionProbe "
        "(main: fixture.interaction.InteractionProbePlugin) in --plugins")


def read_frame(stream):
    length = read_varint(stream)
    if not 0 < length <= 2 * 1024 * 1024:
        raise ValueError(f"Invalid Minecraft frame length: {length}")
    return read_exact(stream, length)


def query_status(host, port, timeout=5):
    """Exercise the native handshake, status request and ping on a fresh channel."""
    started = time.monotonic()
    address = host.encode("utf-8")
    handshake = b"\x00" + varint(763) + varint(len(address)) + address + struct.pack(">H", port) + b"\x01"
    with socket.create_connection((host, port), timeout=timeout) as connection:
        connection.settimeout(timeout)
        connection.sendall(varint(len(handshake)) + handshake + b"\x01\x00")
        with connection.makefile("rb") as stream:
            response = io.BytesIO(read_frame(stream))
            if read_varint(response) != 0:
                raise AssertionError("Expected a Minecraft status response")
            status = json.loads(read_exact(response, read_varint(response)).decode("utf-8"))
            if response.read() or status.get("version", {}).get("protocol") != 763:
                raise AssertionError(f"Invalid Minecraft 1.20.1 status: {status}")
            status_ms = round((time.monotonic() - started) * 1000, 3)
            ping = b"\x01" + struct.pack(">q", time.monotonic_ns())
            connection.sendall(varint(len(ping)) + ping)
            if read_frame(stream) != ping:
                raise AssertionError("Minecraft ping nonce was not echoed")
    return {"statusMs": status_ms, "totalMs": round((time.monotonic() - started) * 1000, 3),
            "version": status["version"], "players": status.get("players"), "pong": True}


def await_first_status(host, port, timeout):
    started = time.monotonic()
    deadline = started + timeout
    early_closes = 0
    while True:
        remaining = deadline - time.monotonic()
        if remaining <= 0:
            raise TimeoutError("Minecraft status did not become available after READY")
        try:
            result = query_status(host, port, remaining)
            result["readyToStatusMs"] = round((time.monotonic() - started) * 1000, 3)
            result["earlyStatusCloses"] = early_closes
            return result
        except EOFError:
            # SERVER_STARTED callbacks run before vanilla builds its first
            # cached status. The native handshake closes status requests while
            # that cache is null. Retry only that startup window, never a timeout.
            early_closes += 1
            time.sleep(min(0.05, max(0, deadline - time.monotonic())))


def read_string(stream):
    return read_exact(stream, read_varint(stream)).decode("utf-8")


def read_command_roots(data):
    """Decode the vanilla 1.20.1 command packet used by the isolated fixtures."""
    nodes = []
    count = read_varint(data)
    if count > 100000:
        raise ValueError("Unreasonable command tree node count")
    for _ in range(count):
        flags = read_exact(data, 1)[0]
        children = [read_varint(data) for _ in range(read_varint(data))]
        if flags & 8:
            read_varint(data)  # Redirect node.
        kind = flags & 3
        name = read_string(data) if kind in (1, 2) else ""
        if kind == 2:
            parser = read_varint(data)
            if parser in (1, 2, 3, 4):  # Brigadier numeric bounds.
                bounds = read_exact(data, 1)[0]
                width = 8 if parser in (2, 4) else 4
                read_exact(data, width * (bool(bounds & 1) + bool(bounds & 2)))
            elif parser == 5:  # brigadier:string mode.
                read_varint(data)
            elif parser in (6, 29):  # entity / score_holder flags.
                read_exact(data, 1)
            elif parser == 40:  # time minimum.
                read_exact(data, 4)
            elif parser in (41, 42, 43, 44):  # Registry key.
                read_string(data)
            elif parser > 50:
                raise ValueError(f"The isolated command fixture has a non-vanilla argument serializer: {parser}")
            if flags & 16:
                read_string(data)  # Server suggestion provider ID.
        nodes.append({"name": name, "children": children, "kind": kind})
    root = read_varint(data)
    if data.read() or root >= count or nodes[root]["kind"] != 0:
        raise AssertionError("Invalid Minecraft command tree root")
    return sorted(nodes[child]["name"] for child in nodes[root]["children"])


def query_offline_login(host, port, timeout=5, commands=False, interaction_report=None):
    """Exercise offline login, optional commands, and real 1.20.1 block packets."""
    interaction_enabled = interaction_report is not None
    if interaction_enabled:
        timeout = max(timeout, 30)
    started = time.monotonic()
    address = host.encode("utf-8")
    handshake = b"\x00" + varint(763) + varint(len(address)) + address + struct.pack(">H", port) + b"\x02"
    username = b"MeldriteProbe"
    login = b"\x00" + varint(len(username)) + username + b"\x00"
    compressed = False
    login_succeeded = None
    result = {"queryCount": 0}
    command_tree = False
    completion = 0
    command_executed = False
    completions = [("/probealias ", ["alpha", "beta"]),
                   ("/probealias alpha ", ["alpha", "beta"]), ("/probealias a", ["alpha"])]
    interaction = None
    packet_count = 0
    block_updates = {}
    action_responses = set()
    if interaction_enabled:
        try:
            fixture_status = json.loads(interaction_report.read_text(encoding="utf-8"))
        except FileNotFoundError as failure:
            raise AssertionError(f"Interaction fixture report is missing: {interaction_report}") from failure
        except (OSError, ValueError) as failure:
            raise AssertionError(f"Cannot read interaction fixture report {interaction_report}: {failure}") from failure
        if fixture_status.get("plugin") != "MeldriteInteractionProbe" or fixture_status.get("status") != "READY":
            raise AssertionError(f"Interaction fixture was not ready at server start: {fixture_status}")
        interaction = {"stage": "wait-command-tree", "report": fixture_status, "blocks": None,
                       "baseline": {}, "pending": None, "nextSequence": 0}

    with socket.create_connection((host, port), timeout=timeout) as connection:
        connection.settimeout(timeout)
        connection.sendall(varint(len(handshake)) + handshake + varint(len(login)) + login)

        def send_play(payload):
            wire = b"\x00" + payload if compressed else payload
            connection.sendall(varint(len(wire)) + wire)

        def request_completion(index):
            partial = completions[index][0].encode("utf-8")
            send_play(b"\x09" + varint(index + 1) + varint(len(partial)) + partial)

        def send_command(command):
            encoded = command.encode("utf-8")
            send_play(b"\x04" + varint(len(encoded)) + encoded
                      + struct.pack(">qq", int(time.time() * 1000), 0)
                      + b"\x00\x00\x00\x00\x00")

        def current_fixture_report():
            try:
                report = json.loads(interaction_report.read_text(encoding="utf-8"))
            except FileNotFoundError as failure:
                raise AssertionError(f"Interaction fixture report disappeared: {interaction_report}") from failure
            except (OSError, ValueError) as failure:
                raise AssertionError(f"Cannot read interaction fixture report {interaction_report}: {failure}") from failure
            if report.get("plugin") != "MeldriteInteractionProbe":
                raise AssertionError(f"Unexpected interaction fixture report: {report}")
            return report

        def validate_interaction_result(report):
            expected = {
                "left": {"cancelled": True, "ignoreCancelled": 0},
                "rightMain": {"cancelled": True, "ignoreCancelled": 0},
                "rightOff": {"cancelled": True, "ignoreCancelled": 0},
                "control": {"cancelled": False, "ignoreCancelled": 1},
            }
            for name, expectation in expected.items():
                event = report.get("events", {}).get(name)
                if not isinstance(event, dict):
                    raise AssertionError(f"Interaction fixture omitted event evidence for {name}: {report}")
                priorities = event.get("priorities", {})
                wanted_priorities = {"LOWEST": 1, "HIGHEST": 1, "MONITOR": 1,
                                     "MONITOR_IGNORE_CANCELLED": expectation["ignoreCancelled"]}
                if priorities != wanted_priorities:
                    raise AssertionError(f"Unexpected interaction listener counts for {name}: {priorities}")
                if event.get("order") != ["LOWEST", "HIGHEST", "MONITOR"]:
                    raise AssertionError(f"Unexpected interaction listener order for {name}: {event.get('order')}")
                if event.get("cancelled") is not expectation["cancelled"]:
                    raise AssertionError(f"Unexpected final cancellation for {name}: {event.get('cancelled')}")
            expected_world_checks = {
                "left.target", "left.neighbor", "rightMain.target", "rightMain.neighbor",
                "rightOff.target", "rightOff.neighbor", "control.target", "control.neighbor", "control.open",
            }
            world_checks = report.get("worldChecks")
            if not isinstance(world_checks, dict) or not expected_world_checks.issubset(world_checks):
                raise AssertionError(f"Interaction fixture omitted final world checks: {report}")
            if any(world_checks[name] is not True for name in expected_world_checks):
                raise AssertionError(f"Interaction fixture final block state checks failed: {world_checks}")
            if report.get("inventoryUnchanged") is not True or report.get("eventsValid") is not True:
                raise AssertionError(f"Interaction fixture inventory/event assertions failed: {report}")
            if report.get("status") != "PASS":
                raise AssertionError(f"Interaction fixture did not pass: {report}")

        def position(value):
            if (not isinstance(value, list) or len(value) != 3
                    or any(not isinstance(axis, int) for axis in value)):
                raise AssertionError(f"Invalid position in interaction fixture report: {value}")
            return tuple(value)

        def issue_interaction_packet(kind, payload, block_names, require_change=False):
            sequence = interaction["nextSequence"]
            interaction["nextSequence"] += 1
            expected_positions = []
            for name in block_names:
                block = interaction["blocks"][name]
                expected_positions.append(position(block["target"]))
                if "neighbor" in block and name != "control":
                    expected_positions.append(position(block["neighbor"]))
            interaction["pending"] = {"kind": kind, "sequence": sequence,
                                       "positions": expected_positions,
                                       "floor": packet_count, "requireChange": require_change}
            interaction["stage"] = "await-" + kind
            send_play(payload(sequence))

        def start_left_action():
            block = interaction["blocks"]["left"]
            pos = position(block["target"])
            issue_interaction_packet(
                "left-start", lambda seq: player_action_packet(0, pos, 1, seq), ["left"])

        def start_left_stop():
            block = interaction["blocks"]["left"]
            pos = position(block["target"])
            issue_interaction_packet(
                "left-stop", lambda seq: player_action_packet(2, pos, 1, seq), ["left"])

        def start_left_abort():
            block = interaction["blocks"]["left"]
            pos = position(block["target"])
            issue_interaction_packet(
                "left-abort", lambda seq: player_action_packet(1, pos, 1, seq), [])

        def start_right_case(name, kind, hand, direction, hit, require_change=False):
            block = interaction["blocks"][name]
            pos = position(block["target"])
            issue_interaction_packet(
                kind, lambda seq: player_interact_block_packet(hand, pos, direction, hit, seq), [name],
                require_change=require_change)

        def advance_interaction():
            if not interaction_enabled or interaction["stage"] in ("wait-command-tree", "done"):
                return
            report = current_fixture_report()
            interaction["report"] = report
            if report.get("status") == "FAIL":
                raise AssertionError(f"Interaction fixture reported failure: {report}")
            if report.get("status") == "PASS":
                validate_interaction_result(report)
                interaction["stage"] = "done"
                return
            if interaction["stage"] == "wait-prepared":
                if report.get("status") != "PREPARED":
                    return
                blocks = report.get("blocks")
                required = {"left", "rightMain", "rightOff", "control"}
                if not isinstance(blocks, dict) or not required.issubset(blocks):
                    raise AssertionError(f"Prepared interaction fixture omitted block cases: {report}")
                addresses = set()
                for name in required:
                    entry = blocks[name]
                    if not isinstance(entry, dict):
                        raise AssertionError(f"Invalid block case {name}: {entry}")
                    addresses.add(position(entry.get("target")))
                    if name != "control":
                        addresses.add(position(entry.get("neighbor")))
                if not addresses.issubset(block_updates):
                    return
                interaction["blocks"] = blocks
                interaction["baseline"] = {address: block_updates[address]["state"] for address in addresses}
                start_left_action()
                return
            pending = interaction.get("pending")
            if pending is not None:
                sequence = pending["sequence"]
                if sequence not in action_responses:
                    return
                for address in pending["positions"]:
                    update = block_updates.get(address)
                    if update is None or update["packet"] <= pending["floor"]:
                        return
                    if pending["requireChange"]:
                        if update["state"] == interaction["baseline"][address]:
                            return
                    elif update["state"] != interaction["baseline"][address]:
                        raise AssertionError(
                            f"Cancelled interaction changed authoritative block {address}: "
                            f"{update['state']} != {interaction['baseline'][address]}")
                kind = pending["kind"]
                interaction["pending"] = None
                if kind == "left-start":
                    interaction["stage"] = "delay-left-stop"
                    interaction["stopDueAt"] = time.monotonic() + 1.2
                elif kind == "left-stop":
                    start_left_abort()
                elif kind == "left-abort":
                    start_right_case("rightMain", "right-main", 0, 5, (1.0, 0.5, 0.5))
                elif kind == "right-main":
                    start_right_case("rightOff", "right-off", 1, 4, (0.0, 0.5, 0.5))
                elif kind == "right-off":
                    start_right_case("control", "control", 0, 1, (0.5, 1.0, 0.5), require_change=True)
                elif kind == "control":
                    send_command("interactionprobe finish")
                    interaction["stage"] = "wait-finish"
                return
            if interaction["stage"] == "delay-left-stop":
                delay = interaction["stopDueAt"] - time.monotonic()
                if delay > 0:
                    time.sleep(delay)
                start_left_stop()

        def interaction_complete():
            return not interaction_enabled or interaction["stage"] == "done"

        def commands_complete():
            return not commands or (command_tree and completion == len(completions) and command_executed)

        with connection.makefile("rb") as stream:
            for _ in range(2000):
                remaining = timeout - (time.monotonic() - started)
                if remaining <= 0:
                    if interaction_enabled and interaction["stage"] != "done":
                        raise TimeoutError(f"Minecraft interaction wire probe stalled at {interaction['stage']}")
                    raise TimeoutError("Minecraft login did not reach Game Join")
                advance_interaction()
                connection.settimeout(remaining)
                try:
                    frame = read_frame(stream)
                except socket.timeout as failure:
                    if interaction_enabled:
                        raise TimeoutError(
                            f"Timed out waiting for Minecraft interaction response at {interaction['stage']}") from failure
                    raise
                if compressed:
                    wrapped = io.BytesIO(frame)
                    size = read_varint(wrapped)
                    frame = zlib.decompress(wrapped.read()) if size else wrapped.read()
                    if size and len(frame) != size:
                        raise AssertionError("Invalid compressed Minecraft frame")
                data = io.BytesIO(frame)
                packet = read_varint(data)
                if login_succeeded is not None:
                    packet_count += 1
                    if packet == 0x28:  # Native 1.20.1 GameJoinS2CPacket.
                        entity_id = struct.unpack(">i", read_exact(data, 4))[0]
                        joined = time.monotonic()
                        result.update({"joined": True, "entityId": entity_id,
                                       "gameJoinAfterLoginMs": round((joined - login_succeeded) * 1000, 3),
                                       "totalMs": round((joined - started) * 1000, 3)})
                        if not commands and not interaction_enabled:
                            return result
                    elif (commands or interaction_enabled) and packet == 0x10:  # CommandTreeS2CPacket.
                        roots = read_command_roots(data)
                        if commands:
                            expected = {"declaredprobe", "implicitprobe", "probealias", "commandfixture:probealias", "fabricprobe"}
                            if not expected.issubset(roots) or "secureprobe" in roots or "commandfixture:secureprobe" in roots:
                                raise AssertionError(f"Wrong command visibility for non-op client: {roots}")
                        if interaction_enabled and "interactionprobe" not in roots:
                            raise AssertionError(f"Interaction fixture command missing from command tree: {roots}")
                        result["commandRoots"] = roots
                        command_tree = True
                        if commands:
                            request_completion(0)
                            send_command("probealias from-wire")
                        if interaction_enabled and interaction["stage"] == "wait-command-tree":
                            interaction["stage"] = "wait-prepared"
                            send_command("interactionprobe prepare")
                    elif commands and packet == 0x0F:  # CommandSuggestionsS2CPacket.
                        transaction, start, length = read_varint(data), read_varint(data), read_varint(data)
                        values = []
                        for _ in range(read_varint(data)):
                            values.append(read_string(data))
                            if read_exact(data, 1) != b"\x00":
                                read_string(data)  # Optional tooltip component.
                        partial, expected = completions[completion]
                        if transaction != completion + 1 or values != expected or start != partial.rfind(" ") + 1:
                            raise AssertionError(f"Wrong wire command completion: {transaction}, {start}, {length}, {values}")
                        result.setdefault("completions", []).append({"input": partial, "start": start, "length": length, "values": values})
                        completion += 1
                        if completion < len(completions):
                            request_completion(completion)
                    elif commands and packet == 0x64:  # GameMessageS2CPacket.
                        message = read_string(data)
                        if "command-fixture-ok:probealias:from-wire" in message:
                            command_executed = True
                            result["commandExecuted"] = True
                    elif (commands or interaction_enabled) and packet == 0x23:
                        send_play(b"\x12" + read_exact(data, 8))  # Native keep-alive reply.
                    elif (commands or interaction_enabled) and packet == 0x3C:
                        read_exact(data, 33)  # Position, rotation and relative-coordinate flags.
                        send_play(b"\x00" + varint(read_varint(data)))  # Teleport confirmation.
                    elif interaction_enabled and packet == PLAY_PLAYER_ACTION_RESPONSE_S2C:
                        sequence = read_varint(data)
                        if data.read():
                            raise AssertionError("Trailing bytes in PlayerActionResponseS2CPacket")
                        action_responses.add(sequence)
                    elif interaction_enabled and packet == PLAY_BLOCK_UPDATE_S2C:
                        block_pos = read_block_pos(data)
                        state_id = read_varint(data)
                        if data.read():
                            raise AssertionError("Trailing bytes in BlockUpdateS2CPacket")
                        block_updates[block_pos] = {"state": state_id, "packet": packet_count}
                    if packet == 0x1A:
                        raise AssertionError("Disconnected before Game Join: " + data.read().decode("utf-8", "replace"))
                    advance_interaction()
                    if result.get("joined") is True and commands_complete() and interaction_complete():
                        result["commandTotalMs"] = round((time.monotonic() - started) * 1000, 3)
                        if interaction_enabled:
                            result["interaction"] = interaction["report"]
                        return result
                elif packet == 3:
                    result["compressionThreshold"] = read_varint(data)
                    compressed = True
                elif packet == 4:
                    transaction = read_varint(data)
                    result["queryCount"] += 1
                    # An unrecognised login query receives vanilla's negative
                    # response. The probe contains no mod-specific channels.
                    response = b"\x02" + varint(transaction) + b"\x00"
                    wire = b"\x00" + response if compressed else response
                    connection.sendall(varint(len(wire)) + wire)
                elif packet == 2:
                    result["uuid"] = str(uuid.UUID(bytes=read_exact(data, 16)))
                    returned_name = read_exact(data, read_varint(data))
                    if returned_name != username:
                        raise AssertionError("Login returned an unexpected player name")
                    login_succeeded = time.monotonic()
                    result["loginSuccessMs"] = round((login_succeeded - started) * 1000, 3)
                elif packet == 0:
                    raise AssertionError("Minecraft login rejected: " + data.read().decode("utf-8", "replace"))
                else:
                    raise AssertionError(f"Unexpected Minecraft login packet: {packet}")
    raise AssertionError("Minecraft login did not reach Game Join")


def mmtk_observation(lines, threads):
    # These are HotSpot unified logs from MMTk's OpenJDK binding, not
    # messages emitted by the server or evidence inferred from JVM options.
    return {
        "selected": any(re.fullmatch(r"\[info\s*\]\[gc\s*\]\s+Using MMTk\s*", line) for line in lines),
        "requestedGcThreads": threads,
        "collectionsReachedResume": sum(bool(re.fullmatch(
            r"\[debug\s*\]\[gc\s*\]\s+Incremented start_the_world counter to \d+\.\s*", line)) for line in lines),
    }


def boot(args, directory, phase):
    command_report = directory / "command-probe.json"
    interaction_report = directory / "interaction-probe.json"
    if args.command_probe:
        command_report.unlink(missing_ok=True)
    if args.interaction_probe:
        interaction_report.unlink(missing_ok=True)
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        port = sock.getsockname()[1]
    command = [str(args.java), "-Xms1G", "-Xmx6G", "-XX:ActiveProcessorCount=2", "-Djava.awt.headless=true"]
    if args.mmtk_gc_threads is not None:
        # Trigger earlier collections in this isolated run, not in normal server launches.
        command.extend(("-XX:+UseThirdPartyHeap",
                        f"-XX:ThirdPartyHeapOptions=plan=Immix,threads={args.mmtk_gc_threads},stress_factor=134217728",
                        "-Xlog:gc=debug:stderr:level,tags"))
    if args.prelogin_baseline:
        command.append("-Dmeldrite.login.prelogin-fast-path.disabled=true")
    command.extend(("-jar", "server test.jar", "nogui", "--port", str(port)))
    (directory / f"{phase}-command.json").write_text(json.dumps(command, indent=2))
    ready = threading.Event()
    observations = []
    environment = os.environ.copy()
    # The relocated artifact must not need this checkout or a build-time cache.
    environment.pop("CLASSPATH", None)
    environment.pop("MELDRITE_RUNTIME_NAMESPACE", None)
    if args.mmtk_gc_threads is not None:
        for key in tuple(environment):
            if key.startswith("MMTK_") or key in ("JDK_JAVA_OPTIONS", "JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS"):
                del environment[key]
    process = subprocess.Popen(command, cwd=directory, env=environment, stdin=subprocess.PIPE,
                               stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True,
                               encoding="utf-8", errors="replace", start_new_session=True)

    def collect():
        with process.stdout as stdout, (directory / f"{phase}-stdout.log").open("w", encoding="utf-8") as output:
            for line in stdout:
                output.write(line)
                output.flush()
                observations.append(line)
                event = meldrite_log_event(line)
                if event and event.get("meldrite") == "status" and event.get("value") == "READY":
                    ready.set()

    reader = threading.Thread(target=collect)
    reader.start()
    stopped = False
    network = []
    login = None
    commands = None
    network_error = None
    deadline = time.monotonic() + args.timeout
    try:
        while process.poll() is None and time.monotonic() < deadline:
            if ready.wait(0.1):
                try:
                    if args.command_probe:
                        if not command_report.is_file():
                            continue
                        commands = json.loads(command_report.read_text())
                        if commands.get("status") != "PASS":
                            raise AssertionError(f"Native command checks failed: {commands}")
                    if args.interaction_probe:
                        if not interaction_report.is_file():
                            raise AssertionError(
                                f"Interaction fixture report is missing when server reached READY: {interaction_report}")
                        fixture = json.loads(interaction_report.read_text(encoding="utf-8"))
                        if fixture.get("plugin") != "MeldriteInteractionProbe" or fixture.get("status") != "READY":
                            raise AssertionError(f"Interaction fixture did not report READY: {fixture}")
                    network.append(await_first_status("127.0.0.1", port, args.network_timeout))
                    network.append(query_status("127.0.0.1", port, args.network_timeout))
                    if args.login_probe or args.interaction_probe:
                        login = query_offline_login("127.0.0.1", port, args.network_timeout, args.command_probe,
                                                    interaction_report if args.interaction_probe else None)
                except Exception as failure:
                    network_error = f"{type(failure).__name__}: {failure}"
                process.stdin.write("save-all flush\nstop\n")
                process.stdin.flush()
                stopped = True
                break
        if not stopped and process.poll() is None:
            process.terminate()
        try:
            code = process.wait(timeout=60)
        except subprocess.TimeoutExpired:
            os.killpg(process.pid, 9)
            code = process.wait(timeout=10)
    finally:
        if process.poll() is None:
            os.killpg(process.pid, 9)
            process.wait()
        try:
            process.stdin.close()
        finally:
            reader.join(timeout=10)
    output = "".join(observations)
    errors = [line.strip() for line in observations if re.search(r"/ERROR\]", line)]
    result = {"ready": ready.is_set(), "stopSent": stopped, "exitCode": code,
              "stopped": any((event := meldrite_log_event(line)) and event.get("meldrite") == "status"
                             and event.get("value") == "STOPPED" for line in observations),
              "eulaRequested": "You need to agree to the EULA" in output,
              "runtime": None, "network": network, "login": login, "networkError": network_error,
              "errors": errors}
    if args.command_probe:
        if commands is None and command_report.is_file():
            commands = json.loads(command_report.read_text())
        result["commands"] = commands
    if args.interaction_probe:
        if interaction_report.is_file():
            result["interactionReport"] = json.loads(interaction_report.read_text(encoding="utf-8"))
        else:
            result["interactionReport"] = None
    for line in observations:
        event = meldrite_log_event(line)
        if event and event.get("meldrite") == "runtime":
            result["runtime"] = event
    if args.mmtk_gc_threads is not None:
        result["mmtk"] = mmtk_observation(observations, args.mmtk_gc_threads)
    (directory / f"{phase}-result.json").write_text(json.dumps(result, indent=2))
    print(phase, result, flush=True)
    if args.mmtk_gc_threads is not None:
        if not result["mmtk"]["selected"]:
            raise AssertionError(f"VM did not report 'Using MMTk'; use the MMTk OpenJDK 21 build; see {directory}")
        runtime = result["runtime"] or {}
        if runtime.get("target") != "1.20.1-fabric" or runtime.get("javaFeature") != 21:
            raise AssertionError(f"MMTk experiment requires a running 1.20.1-fabric server on Java 21; see {directory}")
    if args.eula is None:
        if code != 0 or result["ready"] or not result["eulaRequested"]:
            raise AssertionError(f"Expected vanilla EULA request; see {directory}")
        if not re.search(r"^eula=false$", (directory / "eula.txt").read_text(), re.MULTILINE):
            raise AssertionError("Launcher must not accept the EULA")
    elif code != 0 or not result["ready"] or not result["stopped"] or len(network) != 2 or network_error:
        raise AssertionError(f"Executable server failed; see {directory}")
    elif (args.login_probe or args.interaction_probe) and (login is None or login.get("joined") is not True):
        raise AssertionError(f"Login wire probe did not reach Game Join; see {directory}")
    elif args.command_probe and (commands is None or commands.get("status") != "PASS"):
        raise AssertionError(f"Native command checks failed; see {directory}")
    elif args.interaction_probe and (errors or "Mismatch in destroy block pos:" in output):
        raise AssertionError(f"Interaction server logged errors or stale mining transaction warnings; see {directory}")
    elif args.interaction_probe and (login is None or login.get("interaction", {}).get("status") != "PASS"):
        raise AssertionError(f"Interaction wire probe did not report PASS; see {directory}")
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", type=Path, required=True)
    parser.add_argument("--java", type=Path, required=True)
    parser.add_argument("--eula", type=Path)
    parser.add_argument("--mods", type=Path)
    parser.add_argument("--plugins", type=Path)
    parser.add_argument("--timeout", type=int, default=300)
    parser.add_argument("--network-timeout", type=float, default=5)
    parser.add_argument("--login-probe", action="store_true",
                        help="Verify offline Login Success and Game Join in the copied test world")
    parser.add_argument("--prelogin-baseline", action="store_true",
                        help="Use the original queued pre-login path for a --login-probe latency comparison")
    parser.add_argument("--command-probe", action="store_true",
                        help="Wait for the test-only Bukkit/native command fixtures and verify their report")
    parser.add_argument("--interaction-probe", action="store_true",
                        help="Send real 1.20.1 left/right block interaction packets and verify Bukkit cancellation")
    parser.add_argument("--mmtk-gc-threads", type=int, metavar="N",
                        help="Verify MMTk Immix on 1.20.1-fabric using MMTk OpenJDK 21 and N GC workers (1–64)")
    parser.add_argument("--report", type=Path, default=ROOT / "build/reports/meldrite/executable-server")
    args = parser.parse_args()
    if args.prelogin_baseline and (not args.login_probe or args.eula is None):
        parser.error("--prelogin-baseline requires --login-probe and an existing accepted --eula file")
    if args.mmtk_gc_threads is not None:
        if not 1 <= args.mmtk_gc_threads <= 64:
            parser.error("--mmtk-gc-threads must be between 1 and 64")
        if args.eula is None:
            parser.error("--mmtk-gc-threads requires an existing accepted --eula file to boot and restart the server")
    for name in ("jar", "java", "eula", "mods", "plugins", "report"):
        value = getattr(args, name)
        if value is not None:
            setattr(args, name, value.resolve())
    args.report.mkdir(parents=True, exist_ok=True)
    if args.interaction_probe:
        if args.eula is None:
            raise ValueError("--interaction-probe requires an existing accepted --eula file")
        validate_interaction_fixture(args.plugins)
    directory = Path(tempfile.mkdtemp(prefix="relocated server ", dir=args.report))
    print("Test directory:", directory, flush=True)
    shutil.copy2(args.jar, directory / "server test.jar")
    for name in ("mods", "plugins"):
        source = getattr(args, name)
        if source is not None:
            shutil.copytree(source, directory / name)
    if args.eula is not None:
        if not re.search(r"^\s*eula\s*=\s*true\s*$", args.eula.read_text(), re.MULTILINE):
            raise ValueError("Provide an existing accepted EULA")
        shutil.copy2(args.eula, directory / "eula.txt")
    (directory / "server.properties").write_text(
        "server-ip=127.0.0.1\nonline-mode=false\nview-distance=2\nsimulation-distance=2\nlevel-seed=0\n"
        "level-type=minecraft:flat\ngenerator-settings={\"layers\":[{\"block\":\"minecraft:bedrock\",\"height\":1},"
        "{\"block\":\"minecraft:dirt\",\"height\":2},{\"block\":\"minecraft:grass_block\",\"height\":1}],"
        "\"biome\":\"minecraft:plains\",\"structures\":{}}\n"
        "generate-structures=false\nmotd=Executable server test\n")
    results = {"initial": boot(args, directory, "initial")}
    if args.eula is not None:
        level = directory / "world/level.dat"
        if not level.is_file():
            raise AssertionError("Server did not save the test world")
        before = (directory / "server.properties").read_text().splitlines()
        (directory / "before-restart-server.properties").write_text("\n".join(before) + "\n")
        results["restart"] = boot(args, directory, "restart")
        after = (directory / "server.properties").read_text().splitlines()
        # java.util.Properties.store updates the date comment on every vanilla startup.
        configuration_before = sorted(line for line in before if line and not line.startswith(("#", "!")))
        configuration_after = sorted(line for line in after if line and not line.startswith(("#", "!")))
        if configuration_after != configuration_before:
            raise AssertionError("Restart changed the server configuration:\n" + "\n".join(
                difflib.unified_diff(configuration_before, configuration_after)))
    if args.mmtk_gc_threads is not None and not any(
            phase["mmtk"]["collectionsReachedResume"] for phase in results.values()):
        raise AssertionError(f"MMTk was selected but no GC reached the mutator-resume stage; see {directory}")
    report = {"jar": str(args.jar), "sha256": hashlib.sha256(args.jar.read_bytes()).hexdigest(),
              "serverDirectory": str(directory), "phases": results}
    if args.login_probe:
        report["preloginBaselineRequested"] = args.prelogin_baseline
    (directory / "result.json").write_text(json.dumps(report, indent=2))
    print("Verified:", directory / "result.json", flush=True)


if __name__ == "__main__":
    main()
