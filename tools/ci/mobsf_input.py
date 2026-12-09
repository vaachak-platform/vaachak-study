#!/usr/bin/env python3
"""Scan a tracked-source snapshot with the actual merged release manifest.
Only SARIF artifact paths are rewritten; scanner exit status and findings are retained.
"""
import argparse
import json
from pathlib import Path
import shutil
import subprocess
import sys
import tomllib
from urllib.parse import unquote, urlsplit
import xml.etree.ElementTree as ET

import manifest_security

ROOT = Path(__file__).resolve().parents[2]
MANIFEST = Path("study/src/main/AndroidManifest.xml")
ANDROID = "{http://schemas.android.com/apk/res/android}"


def validate_manifest(raw, catalog):
    root = ET.fromstring(raw)
    versions = tomllib.loads(catalog)["versions"]
    sdk = root.findall("uses-sdk")
    if root.tag != "manifest" or root.get("package") != "org.vaachak.reader.study" or len(sdk) != 1:
        raise ValueError("Expected exactly one effective production uses-sdk")
    minimum = int(sdk[0].get(ANDROID + "minSdkVersion", "0"))
    target = int(sdk[0].get(ANDROID + "targetSdkVersion", "0"))
    if minimum != int(versions["minSdk"]) or target != int(versions["targetSdk"]):
        raise ValueError("Effective SDK values disagree with Gradle version catalog")
    if minimum < 30 or target < 29:
        raise ValueError("Effective SDK violates S01 platform security boundary")
    return minimum, target


def prepare(root, dest):
    root, dest = root.resolve(), dest.resolve()
    if dest.is_relative_to(root) or dest.exists():
        raise ValueError("Use a new isolated scan directory outside the checkout")
    # Refuse ambiguous or stale merged-manifest selection. The task is explicitly
    # run before this script; GitHub hosted jobs begin with a clean build tree.
    merged = list((root / "study/build/intermediates/merged_manifest/release").rglob("AndroidManifest.xml"))
    if len(merged) != 1 or not merged[0].is_file():
        raise ValueError(f"Expected one merged release manifest; found {len(merged)}")
    raw = merged[0].read_bytes()
    minimum, target = validate_manifest(raw, (root / "gradle/libs.versions.toml").read_text())
    manifest_security.verify_variant(root, "release", raw)
    subprocess.run(["git", "-C", str(root), "diff", "--quiet", "HEAD", "--"], check=True)
    files = subprocess.check_output(["git", "-C", str(root), "ls-files", "-z"]).decode().split("\0")
    if str(MANIFEST) not in files:
        raise ValueError("Production manifest is not tracked")
    dest.mkdir(parents=True)
    for name in filter(None, files):
        src = root / name
        if not src.is_file() or src.resolve() != src or not src.is_relative_to(root):
            raise ValueError(f"Unsafe/nonregular tracked path: {name}")
        dst = dest / name
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(src, dst)
    (dest / MANIFEST).write_bytes(raw)
    print(f"Effective release SDK: min={minimum}, target={target}; tracked source snapshot prepared")


def map_uri(uri, scan):
    if uri == ".":  # MobSF project-level best-practice notes
        return uri
    parsed = urlsplit(uri)
    if parsed.scheme not in ("", "file") or parsed.netloc or parsed.query or parsed.fragment:
        raise ValueError(f"Unsupported SARIF artifact URI: {uri}")
    path = Path(unquote(parsed.path))
    if not path.is_absolute():
        path = scan / path
    path = path.resolve()
    # Absolute scan input is emitted for project-wide MobSF advisory notes.
    if path == scan:
        return "."
    if not path.is_relative_to(scan) or not path.is_file():
        raise ValueError(f"SARIF path outside scanned source inventory: {uri}")
    return path.relative_to(scan).as_posix()


def remap(data, scan):
    scan = scan.resolve(strict=True)
    if data.get("version") != "2.1.0" or not data.get("runs"):
        raise ValueError("Missing SARIF runs")
    for run in data["runs"]:
        if "results" not in run or not isinstance(run["results"], list):
            raise ValueError("Missing SARIF results array")
    def visit(value):
        if isinstance(value, dict):
            for key, item in value.items():
                if key == "artifactLocation" and isinstance(item, dict) and "uri" in item:
                    if "uriBaseId" in item:
                        raise ValueError("Unexpected SARIF URI base")
                    item["uri"] = map_uri(item["uri"], scan)
                else:
                    visit(item)
        elif isinstance(value, list):
            for item in value:
                visit(item)
    visit(data)
    return data


def main():
    p = argparse.ArgumentParser(description=__doc__)
    sub = p.add_subparsers(dest="cmd", required=True)
    prep = sub.add_parser("prepare"); prep.add_argument("directory", type=Path)
    report = sub.add_parser("report")
    for arg in ("directory", "raw", "output"):
        report.add_argument(arg, type=Path)
    args = p.parse_args()
    if args.cmd == "prepare":
        prepare(ROOT, args.directory)
    else:
        data = json.loads(args.raw.read_text())
        args.output.write_text(json.dumps(remap(data, args.directory), indent=2) + "\n")
        print("PASS: SARIF paths mapped; findings and severity unchanged")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, KeyError, TypeError, ET.ParseError, subprocess.CalledProcessError) as exc:
        sys.exit(f"STOP: {exc}")
