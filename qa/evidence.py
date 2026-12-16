"""Read real test, lint and APK artifacts. No baseline write mode."""
import hashlib
import json
import os
import re
import subprocess
import tempfile
import xml.etree.ElementTree as ET
import zipfile
from collections import Counter
from pathlib import Path


def sha(data):
    return hashlib.sha256(data).hexdigest()


def load(path):
    return json.loads(Path(path).read_text())


def write(path, data):
    Path(path).write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n")


def lint(path):
    root = ET.parse(path).getroot()
    if root.tag != "issues":
        raise ValueError("Invalid lint report")
    result = Counter()
    for issue in root.findall("issue"):
        loc = issue.find("location")
        source = loc.get("file", "") if loc is not None else ""
        if issue.get("id") == "ObsoleteLintCustomCheck" and source.endswith("/jars/lint.jar"):
            # The registry identity is stable; Gradle cache roots and hashes are host-specific.
            file = re.search(r"/([^/]+)/jars/lint\.jar$", source)[1]
            line = "-"
        else:
            file = source.split("/app/")[-1] if loc is not None else "-"
            line = loc.get("line", "-") if loc is not None else "-"
        message = re.sub(r'[^\s]*?/app/src/', 'src/', issue.attrib["message"])
        if issue.get("id") == "GradleDependency":
            message = message.split(" is available:")[0]
        if issue.get("id") == "LintError":
            message = message.split("Stack:")[0]
        # Keep issue identity at the source location, not totals by severity.
        fingerprint = sha(message.encode())[:16]
        result["|".join((issue.attrib["severity"], issue.attrib["id"], file, line, fingerprint))] += 1
    return result


def tests(folder, required):
    cases = []
    for path in folder.glob("TEST-*.xml"):
        for case in ET.parse(path).iter("testcase"):
            name = case.get("classname") + "." + case.get("name")
            if any(case.find(t) is not None for t in ("error", "failure", "skipped")):
                raise ValueError(name)
            cases.append(name)
    missing = Counter(required) - Counter(cases)
    if missing or not cases:
        raise ValueError(f"Missing tests: {missing}")
    return sorted(cases)


def apk(path):
    tool = os.environ.get("ZIPALIGN", "zipalign")
    elf = os.environ.get("READELF", "llvm-readelf")
    zipcheck = subprocess.run([tool, "-c", "-P", "16", "-v", "4", path],
                              capture_output=True, text=True)
    if zipcheck.returncode not in (0, 1) or "Verification" not in zipcheck.stdout:
        raise ValueError(zipcheck.stderr or "zipalign did not complete")
    libs = {}
    with tempfile.TemporaryDirectory() as tmp, zipfile.ZipFile(path) as archive:
        so = Path(tmp) / "sample.so"
        for item in archive.infolist():
            name = item.filename
            if not name.endswith(".so"):
                continue
            if name in libs or item.compress_type != zipfile.ZIP_STORED:
                raise ValueError("Duplicate or compressed library: " + name)
            data = archive.read(item)
            so.write_bytes(data)
            lines = subprocess.check_output([elf, "-lW", so], text=True).splitlines()
            loads = []
            for line in lines:
                fields = line.split()
                if fields and fields[0] == "LOAD":
                    offset, vaddr, alignment = [int(fields[i], 16) for i in (1, 2, -1)]
                    loads.append([alignment, (offset - vaddr) % 16384])
            if not loads:
                raise ValueError("Missing PT_LOAD " + name)
            entry = next(l for l in zipcheck.stdout.splitlines() if " " + name + " (" in l)
            start = int(entry.split()[0])
            if ("(BAD" in entry) != bool(start % 16384):
                raise ValueError(entry)
            libs[name] = dict(sha256=sha(data), size=len(data), offset=start,
                              zipAligned=start % 16384 == 0, loads=loads,
                              elfAligned=all(a >= 16384 and r == 0 for a, r in loads))
    if not libs or zipcheck.stdout.count("(BAD") != sum(not x["zipAligned"] for x in libs.values()):
        raise ValueError("Unexpected APK layout or non-library alignment error")
    if bool(zipcheck.returncode) != any(not x["zipAligned"] for x in libs.values()):
        raise ValueError("Inconsistent zipalign result")
    return dict(sha256=sha(path.read_bytes()), zipalignExit=zipcheck.returncode, libraries=libs)


def compare_native(result, reference, modern):
    current = result["libraries"]
    old = reference["libraries"]
    if modern:
        if {x.split('/')[1] for x in current} != {x.split('/')[1] for x in old}:
            raise ValueError("ABI set changed")
    elif set(old) != set(current) or any(x["sha256"] != old[n]["sha256"] for n, x in current.items()):
        raise ValueError("Legacy native inventory changed")
    outcomes = {}
    for field in ("zipAligned", "elfAligned"):
        bad = sorted(n for n, x in current.items() if not x[field])
        unexpected = [n for n in bad if modern or old[n][field]]
        outcomes[field] = dict(status="REGRESSION" if unexpected else "KNOWN_FAILURE" if bad else "PASS",
                               failures=bad, unexpected=unexpected)
    return outcomes
