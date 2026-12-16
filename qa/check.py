"""Quality gate for an isolated Gradle checkout. Keep original reports on failure."""
import argparse
import os
import re
import subprocess
import sys
from collections import Counter
from pathlib import Path

from contracts import inventory, require, settings, widgets
from evidence import apk, compare_native, lint, load, tests, write

parser = argparse.ArgumentParser()
parser.add_argument("--policy", choices=["legacy", "modern"], default="legacy")
parser.add_argument("--offline", action="store_true")
args = parser.parse_args()
legacy = args.policy == "legacy"
build = Path("app/build")
out = Path("build/quality")
out.mkdir(parents=True, exist_ok=True)
results = {}
gradle = ["./gradlew", "--max-workers=3", "--console=plain"]
if args.offline:
    gradle.append("--offline")


def check(name, function):
    try:
        status, detail = function()
    except Exception as exc:
        status, detail = "REGRESSION", str(exc)
    results[name] = dict(status=status, detail=detail)
    write(out / "report.json", dict(policy=args.policy, checks=results))
    print(name, status, str(detail)[:300], flush=True)


def task(label, *tasks):
    log = out / (label + ".log")
    with log.open("w") as stream:
        rc = subprocess.call(gradle + list(tasks), stdout=stream, stderr=subprocess.STDOUT)
    if rc:
        print(log.read_text()[-1200:])
    return rc, log.read_text()


def compile_tests():
    rc, _ = task("build", ":app:clean", "-I", "qa/dependencies.gradle", ":app:assembleDebug",
                 ":app:assembleDebugAndroidTest", ":app:testDebugUnitTest", ":app:referenceDependencies")
    require(not rc, "Debug build, dependency resolution or test failure")
    required = load("baseline/tests.json")["jvm"]
    found = tests(build / "test-results/testDebugUnitTest", required)
    graph = load(build / "dependencies.json")
    if legacy:
        require(graph == load("baseline/dependencies.json"), "Resolved dependency drift")
    write(out / "tests.json", found)
    return "PASS", {"jvm": len(found), "deviceApkCompiled": True}


def contracts():
    settings(legacy)
    widgets(legacy)
    inventory()
    return "PASS", "Source and specification checks"


def lint_release():
    rc, log = task("lint-release", ":app:lintDebug", ":app:assembleRelease", "--continue")
    failed = set(re.findall(r"^> Task (\S+) FAILED$", log, re.M))
    named = set(re.findall(r"Execution failed for task '([^']+)'", log))
    allowed = {":app:lintDebug", ":app:lintVitalRelease"}
    require(not rc or (legacy and failed and failed == named and failed <= allowed and
            "BUILD FAILED" in log and "BUILD SUCCESSFUL" not in log), f"Unexpected task failure {failed}, {named}")
    details = {}
    for variant, task_name in [("debug", ":app:lintDebug"), ("release-fatal", ":app:lintVitalRelease")]:
        report = build / f"reports/lint-results-{variant}.xml"
        if variant == "release-fatal" and not report.exists() and not rc:
            continue
        actual = lint(report)
        known = Counter(load(f"baseline/lint-{variant}.json")) if legacy else Counter()
        new = actual - known
        write(out / f"unexpected-{variant}.json", new)
        counts = Counter()
        for key, count in actual.items():
            counts[key.split("|")[0]] += count
        details[variant] = dict(counts)
        require(not new, f"New {variant} diagnostics: {list(new)[:3]}")
        if task_name in failed:
            require(counts["Fatal"] + counts["Error"] > 0, "No matching fatal/error evidence")
            require(("Lint found fatal errors while assembling" if "Vital" in task_name else
                     "Lint found errors in the project") in log, "Non-lint failure")
        elif counts["Fatal"] or counts["Error"]:
            raise ValueError("Lint gate was bypassed")
    return ("KNOWN_FAILURE" if rc or any(details.values()) else "PASS"), details


def native(variant):
    paths = list((build / "outputs/apk" / variant).glob("*.apk"))
    require(len(paths) == 1, "Missing or ambiguous APK")
    result = apk(paths[0])
    write(out / (variant + ".json"), result)
    diff = compare_native(result, load("baseline/native.json")[variant], not legacy)
    if not legacy:
        badging = subprocess.check_output([os.getenv("AAPT", "aapt"), "dump", "badging", paths[0]], text=True)
        require("targetSdkVersion:'37'" in badging and "compileSdkVersion='37'" in badging, "API 37 required")
    for status in ("REGRESSION", "KNOWN_FAILURE", "PASS"):
        if any(value["status"] == status for value in diff.values()):
            return status, diff


check("contracts", contracts)
check("build-unit-dependencies", compile_tests)
check("lint-release", lint_release)
for variant in ("debug", "release"):
    check("native-" + variant, lambda: native(variant))
check("device", lambda: ("NOT_VERIFIED", "Separate qa/runtime.py and qa/visual.py jobs"))
if "GITHUB_STEP_SUMMARY" in os.environ:
    with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as stream:
        for name, result in results.items():
            stream.write(f"- {name} **{result['status']}**\n")
sys.exit(int(any(result["status"] == "REGRESSION" for result in results.values())))
