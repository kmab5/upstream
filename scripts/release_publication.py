"""Stage only verified, persistently signed APKs (universal + 4 ABIs) for GitHub Releases."""
import argparse
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import zipfile

EXPECTED_CERT_SHA256 = "fe67e1375df1f89547a8171edd04e5230ddeef20c5ddac9e6e4249d40996108d"
SUPPORTED_ABIS = {"arm64-v8a", "armeabi-v7a", "x86", "x86_64"}


def release_version(tag: str, properties: str) -> tuple[str, int]:
    match = re.fullmatch(r"v(\d+)\.(\d+)\.(\d+)-(\d+)", tag)
    configured = re.search(r"^upstream\.version=(\S+)$", properties, re.MULTILINE)
    if not match or not configured or configured.group(1) != tag[1:]:
        raise ValueError("Release tag must match upstream.version in gradle.properties exactly.")
    a, b, c, d = map(int, match.groups())
    if not (0 <= b <= 99 and 0 <= c <= 99 and 1 <= d <= 99):
        raise ValueError("Release version components exceed versionCode bounds (0..99, 0..99, 1..99).")
    return f"{a}.{b}.{c}", a * 1_000_000 + b * 10_000 + c * 100 + d


def validate_certificate(output: str, expected: str = EXPECTED_CERT_SHA256) -> None:
    actual = re.search(r"certificate SHA-256 digest:\s*([0-9a-f]{64})", output, re.IGNORECASE)
    if not actual or actual.group(1).lower() != expected.lower():
        raise ValueError("APK does not match the permanent Upstream release certificate.")


def find_apksigner(root: Path) -> Path:
    sdk_dir = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if not sdk_dir:
        local_props = root / "local.properties"
        if local_props.exists():
            match = re.search(r"^sdk\.dir=(.+)$", local_props.read_text(encoding="utf-8"), re.MULTILINE)
            if match:
                sdk_dir = match.group(1).strip().replace("\\\\", "\\").replace("\\:", ":")
    if not sdk_dir:
        raise FileNotFoundError("Android SDK root not found in ANDROID_HOME, ANDROID_SDK_ROOT, or local.properties.")

    build_tools = Path(sdk_dir) / "build-tools"
    if not build_tools.is_dir():
        raise FileNotFoundError(f"Missing build-tools directory at {build_tools}")

    exe_name = "apksigner.bat" if os.name == "nt" else "apksigner"
    candidates = sorted(build_tools.glob(f"*/{exe_name}"), reverse=True)
    if not candidates:
        raise FileNotFoundError(f"Could not find {exe_name} under {build_tools}")
    return candidates[0]


def stage(tag: str, skip_tag_check: bool = False) -> list[Path]:
    root = Path(__file__).resolve().parent.parent
    version, _ = release_version(tag, (root / "gradle.properties").read_text(encoding="utf-8"))
    if not skip_tag_check:
        source = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=root, text=True).strip()
        tagged = subprocess.check_output(["git", "rev-parse", f"{tag}^{{commit}}"], cwd=root, text=True).strip()
        if source != tagged:
            raise ValueError("Checked-out source does not match the release tag.")

    output = root / "app/build/outputs/apk/release"
    destination = root / "build/release-publication"
    destination.mkdir(parents=True, exist_ok=True)
    for stale in destination.glob("*.apk"):
        stale.unlink()

    apksigner = find_apksigner(root)
    metadata = json.loads((output / "output-metadata.json").read_text(encoding="utf-8"))
    seen: set[str | None] = set()
    staged: list[Path] = []

    for item in metadata["elements"]:
        filters = item.get("filters", [])
        if len(filters) == 1 and filters[0].get("filterType") == "ABI":
            abi: str | None = filters[0].get("value")
        elif not filters:
            abi = None
        else:
            raise ValueError(f"Unexpected release output filters: {filters}")

        if (abi is not None and abi not in SUPPORTED_ABIS) or abi in seen:
            raise ValueError(f"Unexpected or duplicate release ABI filter: {filters}")

        apk = output / item["outputFile"]
        if not apk.is_file():
            raise FileNotFoundError(f"Expected release APK missing: {apk}")

        with zipfile.ZipFile(apk) as archive:
            packaged = {
                name.split("/")[1]
                for name in archive.namelist()
                if name.startswith("lib/") and name.endswith(".so")
            }
        expected_abis = {abi} if abi else SUPPORTED_ABIS
        if packaged != expected_abis:
            raise ValueError(f"{apk.name} has architectures {sorted(packaged)}, expected {sorted(expected_abis)}")

        sig = subprocess.run(
            [str(apksigner), "verify", "--print-certs", str(apk)],
            capture_output=True,
            text=True,
            check=True,
        )
        validate_certificate(sig.stdout, EXPECTED_CERT_SHA256)

        suffix = f"-{abi}" if abi else ""
        target = destination / f"upstream-{version}{suffix}.apk"
        shutil.copyfile(apk, target)
        staged.append(target)
        seen.add(abi)

    if seen != SUPPORTED_ABIS | {None}:
        raise ValueError(f"Release requires universal + all four ABI APKs; got {sorted(str(x) for x in seen)}")
    return staged


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--tag", required=True)
    parser.add_argument("--skip-tag-check", action="store_true")
    args = parser.parse_args()
    files = stage(args.tag, skip_tag_check=args.skip_tag_check)
    for f in files:
        print(f"Staged {f.name} ({f.stat().st_size} bytes)")
