"""Run only on a new, disposable AVD. Never target the default adb device."""
import argparse
import json
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "cc.hikamous.anotherwidget"
TEST = "com.tommasoberlose.anotherwidget.LegacyRuntimeTest#"
parser = argparse.ArgumentParser()
parser.add_argument("serial")
parser.add_argument("before")
parser.add_argument("tests")
parser.add_argument("candidate")
parser.add_argument("output", type=Path)
args = parser.parse_args()
out = args.output
out.mkdir(parents=True, exist_ok=False)
report = {k: "NOT_VERIFIED" for k in ("instrumentation", "permission", "launch", "upgrade")}


def adb(*cmd, data=None):
    return subprocess.check_output(["adb", "-s", args.serial, *cmd], input=data, timeout=120)


def shell(*cmd, data=None):
    return adb("shell", *cmd, data=data).decode().strip()


def run(label, selectors, expected):
    log = shell("am", "instrument", "-w", "-r", "-e", "disposable", "aw05",
                *selectors, PACKAGE + ".test/androidx.test.runner.AndroidJUnitRunner")
    (out / (label + ".txt")).write_text(log)
    cases = re.findall(r"INSTRUMENTATION_STATUS: test=(.*)\nINSTRUMENTATION_STATUS_CODE: 0", log)
    if len(cases) != expected or f"OK ({expected} test" not in log:
        raise RuntimeError(label + ": missing, skipped or failed cases\n" + log[-1800:])
    if label == "suite":
        required = json.loads(Path("baseline/tests.json").read_text())["device"]
        if sorted(cases) != sorted(set(required) - {"upgradeFixture"}):
            raise RuntimeError("Unexpected device test inventory")
    report[label + "_cases"] = cases


def installed_version():
    return int(re.search(r"versionCode=(\d+)", shell("dumpsys", "package", PACKAGE))[1])


def main():
    if not re.fullmatch("emulator-[0-9]+", args.serial) or shell("getprop", "ro.kernel.qemu") != "1":
        raise SystemExit("Use a disposable emulator only")
    if PACKAGE in shell("pm list packages " + PACKAGE):
        raise SystemExit("Package already present, refusing to touch it. Start a new AVD.")
    report.update(api=shell("getprop ro.build.version.sdk"), abi=shell("getprop ro.product.cpu.abi"),
                  fingerprint=shell("getprop ro.build.fingerprint"), page=shell("getconf PAGE_SIZE"))
    for command in ("svc wifi disable", "svc data disable", "wm size 1080x1920", "wm density 420",
                    "settings put system font_scale 1.0", "cmd uimode night no", "input keyevent 82"):
        shell(command)
    adb("install", args.before)
    adb("install", args.tests)
    report["before"] = installed_version()
    def compat():
        match = re.search(r"pageSizeCompat=(\d+)", shell("dumpsys package", PACKAGE))
        return int(match[1]) if match else None
    report["pageSizeCompatBefore"] = compat()
    shell("appwidget grantbind --package " + PACKAGE)
    try:
        shell("run-as " + PACKAGE + " mkdir -p cache")
        shell("run-as " + PACKAGE + " sh -c 'cat > cache/settings.tsv'",
              data=Path("spec/settings.tsv").read_bytes())
        run("suite", ["-e", "notClass", TEST + "upgradeFixture"], 21)
        report["instrumentation"] = "PASS"
        for align in range(3):
            for width in (656, 892):
                name = f"widget-{align}-{width}.png"
                png = adb("exec-out", "run-as", PACKAGE, "cat", "cache/" + name)
                if not png.startswith(b"\x89PNG"):
                    raise RuntimeError(name)
                (out / name).write_bytes(png)
        for mode, operation in (("granted", "grant"), ("denied", "revoke")):
            shell("pm", operation, PACKAGE, "android.permission.READ_CALENDAR")
            run(mode, ["-e", "calendar", mode, "-e", "class",
                       TEST + "permissionIsIndependentOfPreference"], 1)
        report["permission"] = "PASS"
    finally:
        shell("appwidget revokebind --package " + PACKAGE)
    # Start the upgrade fixture from an empty install, never clear between seed and verification.
    if shell("pm clear " + PACKAGE) != "Success":
        raise RuntimeError("Cannot isolate fixture")
    def upgrade(phase):
        run(phase, ["-e", "class", TEST + "upgradeFixture", "-e", "upgrade", phase], 1)
    upgrade("seed")
    adb("install", "-r", args.candidate)
    report["after"] = installed_version()
    report["pageSizeCompatAfter"] = compat()
    if report["after"] <= report["before"]:
        raise RuntimeError("Upgrade must increase versionCode")
    upgrade("verify")
    upgrade("reopen")
    report["upgrade"] = "PASS"
    launch = shell("am start -W -n " + PACKAGE + "/com.tommasoberlose.anotherwidget.ui.activities.MainActivity")
    (out / "launch.txt").write_text(launch)
    time.sleep(2)
    if "Status: ok" not in launch or not shell("pidof " + PACKAGE):
        raise RuntimeError(launch)
    def screen():
        shell("uiautomator dump /data/local/tmp/aw05.xml")
        return ET.fromstring(shell("cat /data/local/tmp/aw05.xml"))
    tree = screen()
    warning = tree.find(".//node[@resource-id='android:id/message']")
    if warning is not None and "16 KB compatible" in warning.get("text", ""):
        (out / "compat.png").write_bytes(adb("exec-out", "screencap", "-p"))
        report["nativeCompatibility"] = "KNOWN_FAILURE" if os.getenv("POLICY", "legacy") == "legacy" else "REGRESSION"
        ok = tree.find(".//node[@resource-id='android:id/button2']")
        if report["nativeCompatibility"] != "KNOWN_FAILURE" or ok is None or ok.get("text") != "OK":
            raise RuntimeError("16 KB compatibility dialog")
        # Acknowledge the current dialog only, never select Don't Show Again.
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", ok.get("bounds")))
        shell(f"input tap {(x1+x2)//2} {(y1+y2)//2}")
        tree = screen()
    deny = tree.find(".//node[@resource-id='com.android.permissioncontroller:id/permission_deny_button']")
    if deny is not None:
        (out / "first-permission.png").write_bytes(adb("exec-out", "screencap", "-p"))
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", deny.get("bounds")))
        shell(f"input tap {(x1+x2)//2} {(y1+y2)//2}")
        time.sleep(1)
        tree = screen()
    if not any(node.get("package") == PACKAGE for node in tree.iter("node")):
        raise RuntimeError("Configuration UI not visible")
    (out / "configuration-reference.png").write_bytes(adb("exec-out", "screencap", "-p"))
    report["launch"] = "PASS"
    if report["page"] == "16384" and report["pageSizeCompatAfter"] not in (0, None):
        if report.get("nativeCompatibility") != "KNOWN_FAILURE":
            raise RuntimeError("Review page-size compatibility flags before accepting the runtime")


try:
    main()
except Exception as exc:
    report["execution"] = "REGRESSION"
    report["error"] = str(exc)[:300]
    raise
finally:
    (out / "runtime.json").write_text(json.dumps(report, indent=2) + "\n")
    print(report)
