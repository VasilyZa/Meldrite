#!/usr/bin/env python3
"""Restore pinned file dependencies needed before Gradle can configure this build."""

import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import io
import json
import os
from pathlib import Path
import re
import urllib.request
import xml.etree.ElementTree as ET
import zipfile


ROOT = Path(__file__).resolve().parents[2]
GRADLE_CACHE = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")).resolve() / "caches/modules-2/files-2.1"


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def source_urls(url):
    if not url.startswith("https://"):
        raise ValueError(f"Dependency source must use HTTPS: {url}")
    urls = [url]
    paper = "https://repo.papermc.io/repository/maven-public/"
    if url.startswith(paper):
        # The old Maven endpoint can redirect to an HTML UI. Keep the lock's
        # exact artifact and checksum, using Paper's current raw endpoint.
        urls.insert(0, "https://artifactory.papermc.io/artifactory/universe/" + url[len(paper):])
    central = "https://repo.maven.apache.org/maven2/"
    if url.startswith(central):
        urls.append("https://repo1.maven.org/maven2/" + url[len(central):])
    return urls


def download(url, expected):
    failures = []
    for source in source_urls(url):
        for _ in range(2):
            try:
                request = urllib.request.Request(source, headers={"User-Agent": "Meldrite-CI"})
                with urllib.request.urlopen(request, timeout=30) as response:
                    data = response.read()
                actual = sha256(data)
                if actual != expected:
                    raise ValueError(f"SHA-256 mismatch: expected {expected}, got {actual}")
                return data
            except (OSError, ValueError) as error:
                failures.append(f"{source}: {error}")
                if isinstance(error, ValueError):
                    break
    raise RuntimeError("Unable to fetch pinned dependency:\n" + "\n".join(failures))


def project_cache_path(relative):
    base = (ROOT / ".gradle/meldrite/artifacts").resolve()
    destination = (ROOT / relative).resolve()
    if not destination.is_relative_to(base):
        raise ValueError(f"Dependency cache path escapes project cache: {relative}")
    return destination


def dependencies():
    files = {}

    def add(path, digest, url):
        if not re.fullmatch(r"[0-9a-f]{64}", digest):
            raise ValueError(f"Invalid SHA-256 for {path}")
        entry = (path, digest, url)
        if path in files and files[path] != entry:
            raise ValueError(f"Conflicting dependency locks for {path}")
        files[path] = entry

    def visit(node):
        add(project_cache_path(node["cachePath"]), node["sha256"], node["sourceUrl"])
        add(project_cache_path(node["pomCachePath"]), node["pomHash"], node["pomUrl"])
        for child in node["dependencies"]:
            visit(child)

    for name in ["paper-1.20.1.lock.json", "tools.lock.json"]:
        document = json.loads((ROOT / "contracts/locks" / name).read_text())
        for root in document["roots"]:
            visit(root)

    runtime = json.loads((ROOT / "contracts/profiles/paper-1.20.1/runtime-providers.json").read_text())
    for artifact in runtime["artifacts"]:
        add(project_cache_path(artifact["cachePath"]), artifact["sha256"], artifact["sourceUrl"])

    extra = json.loads((ROOT / ".github/build-dependencies.lock.json").read_text())["artifacts"]
    console = json.loads((ROOT / "contracts/locks/console-3.25.1.lock.json").read_text())
    for artifact in console["artifacts"]:
        module = artifact["module"]
        version = console["version"]
        extra.append({
            "coordinate": f"{console['group']}:{module}:{version}",
            "sha256": artifact["sha256"],
            "sourceUrl": f"https://repo.maven.apache.org/maven2/org/jline/{module}/{version}/{module}-{version}.jar",
        })
    return list(files.values()), extra


def ensure_file(entry, check_only):
    path, expected, url = entry
    if path.is_file():
        if sha256(path.read_bytes()) != expected:
            raise ValueError(f"Cached dependency checksum mismatch: {path}")
        return
    if check_only:
        raise FileNotFoundError(path)
    data = download(url, expected)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data)


def read_bundle_properties(archive):
    resource = "META-INF/meldrite/bundle.properties"
    if archive.namelist().count(resource) != 1:
        raise ValueError("Expected exactly one Meldrite bundle.properties in the archive")
    properties = {}
    with io.TextIOWrapper(archive.open(resource), encoding="utf-8") as stream:
        lines = stream.read().split("\n")
    for line in lines:
        line = line.lstrip(" \t\f")
        if not line or line.startswith(("#", "!")):
            continue
        # Gradle writes this resource with Properties.store. Identity keys
        # are plain; reject alternate keys, continuations and duplicate keys.
        key, separator, value = line.partition("=")
        if not separator or not re.fullmatch(r"[a-zA-Z0-9.]+", key) or value.endswith("\\") or key in properties:
            raise ValueError(f"Invalid or duplicate Meldrite bundle property: {key}")
        properties[key] = value
    return properties


def verify_fabric_bundle(archive, version, minecraft, profile, *, legacy=False):
    properties = read_bundle_properties(archive)
    expected = {
        "meldriteVersion": version,
        "minecraftVersion": minecraft,
        "mainClass": "net.fabricmc.loader.impl.launch.server.FabricServerLauncher",
        "target": f"{minecraft}-fabric",
        "loader": "fabric",
        "profile": profile,
    }
    for key, value in expected.items():
        # Before target IDs, the explicit Fabric launcher was the loader
        # marker. If newer markers are present, they must not contradict it.
        if legacy and key in {"target", "loader", "profile"} and key not in properties:
            continue
        if properties.get(key) != value:
            raise ValueError(f"Meldrite Fabric bundle {key}: expected {value!r}, got {properties.get(key)!r}")


def read_embedded_bundle_artifact(archive, properties, index, filename):
    digest = properties[f"{index}.sha256"]
    if not re.fullmatch(r"[0-9a-f]{64}", digest):
        raise ValueError(f"Invalid embedded artifact SHA-256: {filename}")
    resource = f"META-INF/meldrite/runtime/{digest}/{filename}"
    path = f"libraries/meldrite/{digest}/{filename}"
    if properties.get(f"{index}.resource") != resource or properties.get(f"{index}.path") != path:
        raise ValueError(f"Invalid embedded artifact resource or installation path: {filename}")
    if archive.namelist().count(resource) != 1:
        raise ValueError(f"Missing or duplicate embedded artifact: {filename}")
    data = archive.read(resource)
    if sha256(data) != digest or str(len(data)) != properties[f"{index}.size"]:
        raise ValueError(f"Embedded artifact checksum or size mismatch: {filename}")
    return data


def verify_forge_bundle(archive, version, minecraft, profile, loader_version):
    properties = read_bundle_properties(archive)
    installer = json.loads((ROOT / f"contracts/locks/forge-{minecraft}.lock.json").read_text())
    console = json.loads((ROOT / "contracts/locks/console-3.25.1.lock.json").read_text())
    bootstrap_index = 3 + len(console["artifacts"])
    runtime_mixin = installer["runtimeMixin"]
    expected = {
        "meldriteVersion": version,
        "minecraftVersion": minecraft,
        "target": f"{minecraft}-forge",
        "loader": "forge",
        "loaderVersion": loader_version,
        "profile": profile,
        "artifactCount": str(bootstrap_index + 1),
        "installer": "0",
        "mod": "1",
        "mixin": "2",
        "bootstrap": str(bootstrap_index),
        "mixinReplaces": runtime_mixin["replaces"],
        "0.sha256": installer["sha256"],
        "0.size": str(installer["size"]),
        "2.path": runtime_mixin["path"],
        "2.sha256": runtime_mixin["sha256"],
        "2.size": str(runtime_mixin["size"]),
        "2.launch": "true",
        "2.replaces": runtime_mixin["replaces"],
    }
    for index, artifact in enumerate(console["artifacts"], start=3):
        module = artifact["module"]
        expected.update({
            f"{index}.sha256": artifact["sha256"],
            f"{index}.launch": "true",
            f"{index}.bootModule": "true",
        })
        if module in {"jline-reader", "jline-terminal"}:
            expected[f"{index}.replaces"] = f"libraries/org/jline/{module}/3.12.1/{module}-3.12.1.jar"
    for key, value in expected.items():
        if properties.get(key) != value:
            raise ValueError(f"Meldrite Forge bundle {key}: expected {value!r}, got {properties.get(key)!r}")
    mod = read_embedded_bundle_artifact(archive, properties, 1, "meldrite.jar")
    for index, artifact in enumerate(console["artifacts"], start=3):
        filename = f"{artifact['module']}-{console['version']}.jar"
        read_embedded_bundle_artifact(archive, properties, index, filename)
    bootstrap = read_embedded_bundle_artifact(archive, properties, bootstrap_index, "forge-bootstrap.jar")
    with zipfile.ZipFile(io.BytesIO(bootstrap)) as bootstrap_archive:
        if bootstrap_archive.testzip() is not None:
            raise ValueError("Invalid embedded Meldrite Forge bootstrap archive")
        for resource in ("META-INF/MANIFEST.MF", "dev/meldrite/v1201/forge/launch/ForgeBootstrap.class"):
            if bootstrap_archive.namelist().count(resource) != 1:
                raise ValueError(f"Missing or duplicate Forge bootstrap resource {resource}")
        manifest = bootstrap_archive.read("META-INF/MANIFEST.MF").decode("utf-8").splitlines()
        if "Automatic-Module-Name: dev.meldrite.forge.launch" not in manifest:
            raise ValueError("Invalid Meldrite Forge bootstrap module")
    for resource in ("dev/meldrite/bootstrap/RuntimeAgent.class", "dev/meldrite/bootstrap/RuntimeAgent$AgentBridge.class",
                     "dev/meldrite/bootstrap/RuntimeAgent$AgentBridgeMBean.class"):
        if archive.namelist().count(resource) != 1:
            raise ValueError(f"Missing or duplicate launcher agent resource {resource}")
    manifest = archive.read("META-INF/MANIFEST.MF").decode("utf-8").splitlines()
    if "Main-Class: dev.meldrite.distribution.mc1201.forge.ServerLauncher" not in manifest:
        raise ValueError("Invalid Meldrite Forge launcher entry point")
    if "Launcher-Agent-Class: dev.meldrite.bootstrap.RuntimeAgent" not in manifest:
        raise ValueError("Invalid Meldrite launcher agent entry point")
    for resource in ("forge-runtime.properties", "forge-install.properties", "forge-install-profile.json",
                     "unix_args.txt", "win_args.txt"):
        if archive.namelist().count(f"META-INF/meldrite/{resource}") != 1:
            raise ValueError(f"Missing or duplicate Forge installation resource {resource}")
    with zipfile.ZipFile(io.BytesIO(mod)) as mod_archive:
        if mod_archive.testzip() is not None:
            raise ValueError("Invalid embedded Meldrite Forge Mod archive")
        for resource in ("META-INF/mods.toml", "META-INF/accesstransformer.cfg",
                         "meldrite-forge.mixins.json", "meldrite-forge.refmap.json",
                         "dev/meldrite/paper/map/VectorMapColorConverter.class",
                         "dev/meldrite/v1201/perf/VectorCollisionKernel.class",
                         "dev/meldrite/v1201/perf/VectorDistanceKernel.class"):
            if mod_archive.namelist().count(resource) != 1:
                raise ValueError(f"Missing or duplicate Forge Mod resource {resource}")
        if any(name.startswith("dev/meldrite/v1201/forge/launch/") for name in mod_archive.namelist()):
            raise ValueError("Forge launcher helper must be owned by its parent module")
        mixins = json.loads(mod_archive.read("meldrite-forge.mixins.json"))
        if mixins.get("minVersion") != runtime_mixin["coordinate"].rsplit(":", 1)[1]:
            raise ValueError("Forge business Mixins and the pinned runtime require different Mixin versions")


def release_archive(entry):
    if entry.get("archiveRelease") != "latest":
        return download(entry["sourceUrl"], entry["archiveSha256"])
    request = urllib.request.Request(entry["sourceUrl"], headers={
        "User-Agent": "Meldrite-CI", "Accept": "application/vnd.github+json"})
    with urllib.request.urlopen(request, timeout=30) as response:
        release = json.load(response)
    # Recognize only versions emitted by the legacy and target-aware
    # builds. In particular, no other loader can be hidden in the prefix.
    assets = []
    for asset in release["assets"]:
        match = re.fullmatch(
            r"meldrite-([0-9]{4}\.[0-9]{2}\.[0-9]{2}\.(?:0|[1-9][0-9]*)-1\.20\.1(-fabric)?-release)\.jar",
            asset["name"],
        )
        if match:
            assets.append((asset, match[1], match[2] is None))
    if len(assets) != 1:
        raise ValueError("Latest release must contain exactly one legacy or target-aware Minecraft 1.20.1 Fabric release JAR")
    asset, version, legacy = assets[0]
    digest = asset.get("digest") or ""
    if not re.fullmatch(r"sha256:[0-9a-f]{64}", digest):
        raise ValueError("Latest release JAR has no valid SHA-256 asset digest")
    print(f"Fetching dependency archive from latest release: {release['tag_name']}")
    data = download(asset["browser_download_url"], digest.removeprefix("sha256:"))
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        verify_fabric_bundle(archive, version, "1.20.1", "paper-1.20.1", legacy=legacy)
    return data


def ensure_extra(entry, check_only):
    group, module, version = entry["coordinate"].split(":")
    classifier = "-" + entry["classifier"] if "classifier" in entry else ""
    filename = f"{module}-{version}{classifier}.jar"
    if entry.get("cache") == "project":
        ensure_file((project_cache_path(f".gradle/meldrite/artifacts/{group}/{module}/{version}/{filename}"),
                     entry["sha256"], entry["sourceUrl"]), check_only)
        return
    directory = GRADLE_CACHE / group / module / version
    existing = list(directory.glob(f"*/{filename}"))
    if existing:
        if len(existing) != 1 or sha256(existing[0].read_bytes()) != entry["sha256"]:
            raise ValueError(f"Unexpected cached file dependency: {directory}/{filename}")
        return
    if check_only:
        raise FileNotFoundError(directory / filename)
    if "archiveEntry" in entry:
        # This vendor dependency is already embedded in a pinned release.
        # Check the archive as well as the extracted dependency, never run it.
        archive = release_archive(entry)
        with zipfile.ZipFile(io.BytesIO(archive)) as bundle:
            data = bundle.read(entry["archiveEntry"])
        if sha256(data) != entry["sha256"]:
            raise ValueError(f"Embedded dependency checksum mismatch: {filename}")
    else:
        data = download(entry["sourceUrl"], entry["sha256"])
    # Match Gradle's content-addressed directory so later resolution does not
    # create duplicate files for the build's singleFile lookups.
    path = directory / hashlib.sha1(data).hexdigest() / filename
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data)


def trust_loom_outputs():
    path = ROOT / "gradle/verification-metadata.xml"
    text = path.read_text()
    ns = {"v": "https://schema.gradle.org/dependency-verification"}
    document = ET.fromstring(text)
    config = document.find("v:configuration", ns)
    rules = []
    for minecraft, variant in (("1.20.1", "merged"), ("1.21.1", "server")):
        name = f"minecraft-{variant}-[0-9a-f]{{10}}"
        version = re.escape(f"{minecraft}-loom.mappings.{minecraft.replace('.', '_')}.layered+hash.2198-v2")
        rules.append({
            "group": r"net\.minecraft", "name": name, "version": version,
            "file": f"{name}-{version}[.](jar|pom)", "regex": "true",
            "reason": "Local Loom output from verified Minecraft inputs",
        })
    # Bound remapping exemptions to checksum-pinned source modules. Loom also
    # publishes minimal local POMs, and sources only when supplied upstream.
    for component in document.findall("v:components/v:component", ns):
        group, module, version = (component.get(key) for key in ("group", "name", "version"))
        if group != "net.fabricmc.fabric-api" and (group, module) != ("me.lucko", "fabric-permissions-api"):
            continue
        verified = {
            artifact.get("name") for artifact in component.findall("v:artifact", ns)
            if any(re.fullmatch(r"[0-9a-f]{64}", checksum.get("value", ""))
                   for checksum in artifact.findall("v:sha256", ns))
        }
        if f"{module}-{version}.jar" not in verified:
            continue
        name = re.escape(module) + "-[0-9a-f]{8}"
        suffix = "[.](jar|pom)"
        if f"{module}-{version}-sources.jar" in verified:
            suffix = "([.](jar|pom)|-sources[.]jar)"
        rules.append({
            "group": re.escape(f"remapped.{group}"), "name": name,
            "version": re.escape(version), "file": f"{name}-{re.escape(version)}{suffix}",
            "regex": "true", "reason": "Local Loom remapping of separately verified Mod inputs",
        })
    rules.append({
        "group": "loom", "name": "mappings", "version": "layered+hash.2198",
        "file": "mappings-layered+hash.2198.jar",
        "reason": "Local Loom official mapping archive from verified Minecraft mapping inputs",
    })
    trusted = "      <trusted-artifacts>\n" + "".join(
        "         " + ET.tostring(ET.Element("trust", rule), encoding="unicode") + "\n"
        for rule in rules
    ) + "      </trusted-artifacts>\n"
    existing = config.find("v:trusted-artifacts", ns)
    if existing is not None:
        expected = [(rule, 0) for rule in rules]
        actual = [(rule.attrib, len(rule)) for rule in existing]
        if actual != expected or any(rule.tag != f"{{{ns['v']}}}trust" for rule in existing):
            raise ValueError("Review existing trusted artifacts before changing CI verification")
        return
    # Locally transformed jars have nondeterministic ZIP bytes. The original
    # Minecraft/Mod inputs remain subject to the committed hash checks.
    marker = "   </configuration>"
    if text.count(marker) != 1:
        raise ValueError("Cannot locate dependency verification configuration")
    path.write_text(text.replace(marker, trusted + marker))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check-cache", action="store_true", help="Verify existing files without downloading or modifying them")
    parser.add_argument("--trust-loom-outputs", action="store_true", help="Prepare generated-output verification in the CI checkout")
    args = parser.parse_args()
    if args.check_cache and args.trust_loom_outputs:
        parser.error("--check-cache must not modify verification metadata")
    files, extra = dependencies()
    with ThreadPoolExecutor(max_workers=4) as workers:
        list(workers.map(lambda entry: ensure_file(entry, args.check_cache), files))
        list(workers.map(lambda entry: ensure_extra(entry, args.check_cache), extra))
    if args.trust_loom_outputs:
        trust_loom_outputs()
    print(f"Verified {len(files)} locked contract files and {len(extra)} build dependencies")


if __name__ == "__main__":
    main()
