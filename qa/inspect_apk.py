"""Standalone check for an externally built APK, independent of the host build."""
import argparse
from pathlib import Path
from evidence import apk, compare_native, load, write

parser = argparse.ArgumentParser()
parser.add_argument("file", type=Path)
parser.add_argument("report", type=Path)
parser.add_argument("--policy", choices=["legacy", "modern"], required=True)
parser.add_argument("--variant", choices=["debug", "release"], required=True)
args = parser.parse_args()
data = apk(args.file)
data["checks"] = compare_native(data, load("baseline/native.json")[args.variant], args.policy == "modern")
write(args.report, data)
for name, check in data["checks"].items():
    print(name, check["status"], len(check["failures"]))
if any(check["status"] == "REGRESSION" for check in data["checks"].values()):
    raise SystemExit(1)
