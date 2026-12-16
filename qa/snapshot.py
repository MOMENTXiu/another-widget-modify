"""Reconstruct a clean production tree and optionally overlay the test harness."""
import argparse
import hashlib
import shutil
import subprocess
from pathlib import Path
from evidence import load

p = argparse.ArgumentParser()
p.add_argument("destination", type=Path)
p.add_argument("--harness", action="store_true")
args = p.parse_args()
target = args.destination.resolve()
source = load("baseline/manifest.json")["source"]
rev = source["revision"]
tree = subprocess.check_output(["git", "rev-parse", rev + "^{tree}"]).decode().strip()
index = subprocess.check_output(["git", "ls-tree", "-r", rev])
reference = Path("baseline/tracked.tsv").read_bytes()
entries = b"".join(line.replace(b" blob ", b" ").replace(b"\t", b" 0\t", 1)
                   for line in index.splitlines(keepends=True))
if (tree != source["tree"] or entries != reference or
        hashlib.sha256(reference).hexdigest() != source["snapshot"]["indexSha256"]):
    raise SystemExit("Source tree or inventory mismatch")
if Path.cwd() in target.parents:
    raise SystemExit("Use a new directory outside this checkout")
target.mkdir(parents=True, exist_ok=False)
with subprocess.Popen(["git", "archive", rev], stdout=subprocess.PIPE) as proc:
    subprocess.run(["tar", "-xf", "-", "-C", target], stdin=proc.stdout, check=True)
    if proc.wait():
        raise SystemExit("git archive failed")
if args.harness:
    for folder in ("qa", "spec", "baseline", "app/src/test", "app/src/androidTest"):
        shutil.copytree(folder, target / folder, dirs_exist_ok=True, ignore=shutil.ignore_patterns("__pycache__"))
print(rev, tree, target)
