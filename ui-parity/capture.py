#!/usr/bin/env python3
"""Android 基准截图采集（adb）。

单张：
    python capture.py --serial <device> --name home --out baselines/android

步骤表批量（推荐，配合 pages.example.json 使用）：
    python capture.py --serial <device> --steps pages.example.json --out baselines/android

步骤表格式：
[
  {"name": "home.light", "cmds": [["shell", "input", "keyevent", "KEYCODE_HOME"]], "wait": 1.5},
  {"name": "settings.light", "cmds": [["shell", "input", "tap", "700", "1200"]], "wait": 1.0}
]
每个条目会在执行完 cmds（依次 adb <cmd...>）后等待 wait 秒再截图。
"""
import argparse
import json
import subprocess
import time
from pathlib import Path


def adb(serial, args):
    cmd = ["adb"] + (["-s", serial] if serial else []) + list(args)
    subprocess.run(cmd, check=True, capture_output=True)


def capture(serial, name, out_dir):
    out_dir = Path(out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    remote = f"/sdcard/{name}.png"
    adb(serial, ["shell", "screencap", "-p", remote])
    local = out_dir / f"{name}.png"
    adb(serial, ["pull", remote, str(local)])
    adb(serial, ["shell", "rm", "-f", remote])
    print(f"captured {local}")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--serial", default="")
    ap.add_argument("--name", default="")
    ap.add_argument("--steps", default="")
    ap.add_argument("--out", required=True)
    args = ap.parse_args()

    if args.steps:
        steps = json.loads(Path(args.steps).read_text(encoding="utf-8"))
        for step in steps:
            for c in step.get("cmds", []):
                adb(args.serial, c)
            time.sleep(float(step.get("wait", 1.0)))
            capture(args.serial, step["name"], args.out)
        return

    if not args.name:
        raise SystemExit("必须提供 --name 或 --steps")
    capture(args.serial, args.name, args.out)


if __name__ == "__main__":
    main()
