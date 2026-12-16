"""Check the recorded evidence for internal consistency; never regenerate it from a candidate."""
from pathlib import Path
import hashlib
import re
import sys
import subprocess
from evidence import load
from contracts import require

base = Path("baseline")
m = load(base / "manifest.json")
source = m["source"]
tests = load(base / "tests.json")
expected = m["tests"]
require(len(set(tests["jvm"])) == expected["currentJvm"], "JVM inventory")
require(len(set(tests["device"])) == expected["currentDevice"], "Device inventory")
require(len([t for t in tests["jvm"] if ".LegacyContractTest." not in t]) == expected["originalJvm"],
        "Original JVM count")
require(sum(1 for _ in open(base / source["beforeCommit"]["inventory"])) == source["beforeCommit"]["tracked"],
        "Initial tracked inventory")
initial = (base / source["beforeCommit"]["inventory"]).read_bytes()
require(hashlib.sha256(initial).hexdigest() == source["beforeCommit"]["inventorySha256"],
        "Initial tracked inventory digest")
require(sum(1 for _ in open(base / source["snapshot"]["files"])) == source["snapshot"]["tracked"],
        "Tracked inventory")
require(hashlib.sha256((base / source["snapshot"]["files"]).read_bytes()).hexdigest() ==
        source["snapshot"]["indexSha256"], "Tracked inventory digest")
initialStatus = (base / source["beforeCommit"]["paths"]).read_text().splitlines()
require(len(initialStatus) == 11 and sum(l.startswith(" M ") for l in initialStatus) ==
        source["beforeCommit"]["modified"] and sum(l.startswith("?? ") for l in initialStatus) ==
        source["beforeCommit"]["untracked"], "Initial status")
require(hashlib.sha1(subprocess.check_output(
    ["git", "diff", source["phase0"], source["revision"], "--", ".",
     ":!app/src/main/res/xml/wide_widget_info.xml"])).hexdigest() ==
    source["beforeCommit"]["diffSha1"], "Initial tracked diff digest")
native = load(base / m["native"]["inventory"])
for variant, ref in m["artifacts"].items():
    apk = native[variant]
    libs = apk["libraries"]
    require(ref["sha256"] == apk["sha256"] and len(libs) == ref["count"], variant)
    loads = [pair for lib in libs.values() for pair in lib["loads"]]
    require(len(loads) == m["native"]["totalLoadCount"], variant)
    require(sum(a < 16384 or r != 0 for a, r in loads) == m["native"]["badLoadCount"], variant)
    for name, lib in libs.items():
        require(Path(name).name in m["native"]["sources"], name)
        require(lib["zipAligned"] == (lib["offset"] % 16384 == 0), name)
        require(lib["elfAligned"] == all(a >= 16384 and r == 0 for a, r in lib["loads"]), name)
    for key in ("zip", "elf"):
        require(sum(not lib[key + "Aligned"] for lib in libs.values()) == ref[key + "Bad"], variant)
for env in m["runtime"]:
    report = load(base / env["evidence"])
    require((int(report["api"]), int(report["page"]), report["abi"]) ==
            (env["api"], env["page"], env["abi"]), env)
    require(report["before"] == 139 and report["after"] == expected["controlVersion"], env)
    require(set(report["suite_cases"] + report["seed_cases"]) == set(tests["device"]), env)
    for stage in ("seed", "verify", "reopen"):
        require(report[stage + "_cases"] == ["upgradeFixture"], stage)
    for stage in ("granted", "denied"):
        require(report[stage + "_cases"] == ["permissionIsIndependentOfPreference"], stage)
    visual = load(base / env["visual"])["images"]
    require(len(visual) == 6 and all((base / "visual" / f).exists() for f in visual), env)
    if "warning" in env:
        require(env["status"] == report["nativeCompatibility"] == "KNOWN_FAILURE", env)
        require((base / env["warning"]).exists(), env)
index = subprocess.check_output(["git", "ls-tree", "-r", source["phase0"]])
entries = b"".join(line.replace(b" blob ", b" ").replace(b"\t", b" 0\t", 1)
                   for line in index.splitlines(keepends=True))
require(entries == initial, "Initial tracked entries differ from the Phase 0 commit")
snapshot = subprocess.check_output(["git", "ls-tree", "-r", source["revision"]])
entries = b"".join(line.replace(b" blob ", b" ").replace(b"\t", b" 0\t", 1)
                   for line in snapshot.splitlines(keepends=True))
require(entries == (base / source["snapshot"]["files"]).read_bytes(),
        "Before tracked entries differ from the fixed revision")

for folder in [Path("spec"), Path("docs/handoff")]:
    for doc in folder.glob("*.md"):
        for target in re.findall(r"\]\(([^)]+)\)", doc.read_text()):
            if not target.startswith("https://"):
                require((doc.parent / target.split("#")[0]).exists(), (doc, target))
print("PASS: manifest, test inventories, native evidence, runtime records and local links")

# On subsequent PRs, never let an implementation change grant itself a waiver.
if len(sys.argv) == 2:
    rev = sys.argv[1]
    require(re.fullmatch(r"[0-9a-f]{40}", rev), "Expected PR base SHA")
    def git(*cmd):
        return subprocess.check_output(["git", *cmd], text=True)
    if git("ls-tree", rev, "--", "baseline/manifest.json"):
        files = git("diff", "--no-renames", "--name-only", rev + "...HEAD").splitlines()
        protected = ("baseline/", "spec/", "qa/", ".github/workflows/", "AGENTS.md")
        production = ("app/src/main/", "app/build.gradle", "gradle/", "gradlew",
                      "build.gradle", "settings.gradle", "gradle.properties")
        if any(f.startswith(production) for f in files):
            require(not any(f.startswith(protected) for f in files), "Separate contract and production PRs")
            old = set(git("ls-tree", "-r", "--name-only", rev, "--", "app/src/test",
                          "app/src/androidTest").splitlines())
            require(not old.intersection(files), "Review existing test changes independently")
