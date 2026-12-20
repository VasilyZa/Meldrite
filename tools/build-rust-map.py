#!/usr/bin/env python3
"""Build the optional Paper 1.20.1 map kernel for the local Windows, Linux or macOS system."""
import argparse
import os
from pathlib import Path
import platform
import subprocess

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "adapters/paper-1.20.1/native/map-colors"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java-home", type=Path, default=os.environ.get("JAVA_HOME"),
                        help="path to the Java 21 JDK (defaults to JAVA_HOME)")
    args = parser.parse_args()
    system = platform.system()
    machine = platform.machine().lower()
    if machine in ("amd64", "x86_64"):
        arch = "x86_64"
    elif machine in ("arm64", "aarch64"):
        arch = "aarch64"
    else:
        parser.error("supported architectures: x86-64 and arm64")
    if system not in ("Windows", "Linux", "Darwin"):
        parser.error("supported build hosts: Windows, Linux and macOS")
    windows = system == "Windows"
    macos = system == "Darwin"
    if args.java_home is None:
        parser.error("set JAVA_HOME or supply --java-home")
    include = args.java_home.resolve() / "include"
    system_include = include / ("win32" if windows else "darwin" if macos else "linux")
    if not (include / "jni.h").is_file() or not (system_include / "jni_md.h").is_file():
        parser.error(f"JNI headers not found under {include}")
    if windows:
        target = f"{arch}-pc-windows-msvc"
    elif macos:
        target = f"{arch}-apple-darwin"
    else:
        target = f"{arch}-unknown-linux-gnu"
    out = ROOT / "build/rust-map-colors" / target
    out.mkdir(parents=True, exist_ok=True)
    cargo_output = out / "cargo"
    subprocess.run(["cargo", "build", "--release", "--locked", "--offline", "--target", target,
                    "--target-dir", str(cargo_output), "--manifest-path", str(SOURCE / "Cargo.toml")], check=True)
    rust_output = cargo_output / target / "release"
    if windows:
        binary = out / "meldrite_map_colors.dll"
        command = ["cl", "/nologo", "/O2", "/W4", "/WX", "/MD", "/LD", f"/I{include}", f"/I{system_include}",
                   str(SOURCE / "jni.c"), str(rust_output / "meldrite_map_colors.lib"),
                   "advapi32.lib", "ws2_32.lib", "userenv.lib", "ntdll.lib", "bcrypt.lib",
                   "/link", f"/OUT:{binary}"]
    else:
        extension = ".dylib" if macos else ".so"
        binary = out / f"libmeldrite_map_colors{extension}"
        command = ["cc", "-std=c11", "-O2", "-Wall", "-Wextra", "-Werror", "-fPIC",
                   "-dynamiclib" if macos else "-shared", f"-I{include}", f"-I{system_include}",
                   str(SOURCE / "jni.c"), str(rust_output / f"libmeldrite_map_colors.a")]
        if macos:
            command += ["-Wl,-undefined,dynamic_lookup"]
        else:
            command += ["-Wl,--exclude-libs,ALL", "-Wl,-z,defs", "-ldl", "-lpthread", "-lm", "-lrt", "-lutil"]
        command += ["-o", str(binary)]
    subprocess.run(command, cwd=out, check=True)
    print(binary)


if __name__ == "__main__":
    main()
