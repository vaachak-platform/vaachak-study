#!/usr/bin/env python3
"""Configure only the disposable GitHub Actions Study AVD before boot."""
import os
from pathlib import Path

AVD = "vaachak-study-ci-api35"
IMAGE = "system-images/android-35/google_apis/x86_64"
SETTINGS = {
    "hw.lcd.width": "1404",
    "hw.lcd.height": "1872",
    "hw.lcd.density": "280",
    "skin.name": "1404x1872",
    "skin.path": "_no_skin",
    "hw.initialOrientation": "portrait",
    "hw.cpu.ncore": "4",
    "hw.ramSize": "4096",
    "vm.heapSize": "228",
    "disk.dataPartition.size": "10G",
}


def key(line):
    return line.partition("=")[0].strip() if "=" in line else ""


def values(lines, name):
    return [line.partition("=")[2].strip() for line in lines if key(line) == name]


def normalize(raw):
    lines = raw.splitlines()
    image = values(lines, "image.sysdir.1")
    if len(image) != 1 or not image[0].rstrip("/").endswith(IMAGE):
        raise ValueError(f"Unexpected system image: {image}")
    remove = set(SETTINGS) | {"hw.heapSize"}
    updated = [line for line in lines if key(line) not in remove]
    updated.extend(f"{name}={value}" for name, value in SETTINGS.items())
    return "\n".join(updated) + "\n"


def configure(env):
    if env.get("GITHUB_ACTIONS") != "true":
        raise ValueError("Restricted to GitHub Actions")
    if not env.get("ANDROID_AVD_HOME"):
        raise ValueError("Missing ANDROID_AVD_HOME")
    home = Path(env["ANDROID_AVD_HOME"]).resolve(strict=True)
    config = home / (AVD + ".avd") / "config.ini"
    if not config.is_file() or config.resolve() != config:
        raise ValueError(f"Missing or unsafe CI AVD config: {config}")
    config.write_text(normalize(config.read_text()))
    lines = config.read_text().splitlines()
    for name, value in SETTINGS.items():
        if values(lines, name) != [value]:
            raise ValueError(f"AVD setting validation failed: {name}")
        print(f"{name}={value}")
    if values(lines, "hw.heapSize"):
        raise ValueError("Unexpected alternate heap key")
    print("PASS: E Ink-equivalent CI AVD configured before boot")


if __name__ == "__main__":
    try:
        configure(os.environ)
    except (OSError, ValueError) as exc:
        raise SystemExit(f"STOP: {exc}") from exc
