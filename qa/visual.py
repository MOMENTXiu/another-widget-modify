"""Compare the desktop layer only. Never update expected images in a test."""
import json
import sys
from pathlib import Path
from PIL import Image, ImageChops, ImageStat


def compare(actual, expected, exact):
    a, b = [Image.open(p).convert("RGBA") for p in (actual, expected)]
    if a.size != b.size or not a.getbbox():
        raise ValueError(f"empty or changed dimensions: {actual}")
    delta = ImageChops.difference(a, b)
    # Include alpha and all color channels. A plain RGBA getbbox ignores RGB-only diffs.
    error = max(ImageStat.Stat(delta).mean)
    changed = sum(max(pixel) > 24 for pixel in delta.get_flattened_data()) / (a.width * a.height)
    passed = error == 0 if exact else error <= 2 and changed <= 0.025
    return dict(status="PASS" if passed else "REGRESSION", meanMax=error, changed=changed)


if __name__ == "__main__":
    root = Path(sys.argv[1])
    report = json.loads((root / "runtime.json").read_text())
    reference = json.loads(Path("baseline/runtime.json").read_text())
    exact = report["fingerprint"] == reference["fingerprint"]
    results = {}
    for mode in range(3):
        for width in (656, 892):
            name = f"widget-{mode}-{width}.png"
            results[name] = compare(root / name, Path("baseline/visual") / name, exact)
    (root / "visual.json").write_text(json.dumps(dict(exact=exact, images=results), indent=2) + "\n")
    print(results)
    sys.exit(int(any(r["status"] != "PASS" for r in results.values())))
