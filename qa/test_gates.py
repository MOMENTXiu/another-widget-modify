"""Negative controls. A gate which accepts these changes cannot protect a baseline."""
import unittest
from collections import Counter
from copy import deepcopy
from pathlib import Path
from tempfile import TemporaryDirectory
from PIL import Image
from evidence import compare_native, lint, load, tests
from visual import compare


class Gates(unittest.TestCase):
    def test_swapped_zip_failure_is_new_even_at_same_count(self):
        old = load("baseline/native.json")["debug"]
        new = deepcopy(old)
        for expected in (True, False):
            name = next(k for k,v in old["libraries"].items() if v["zipAligned"] == expected)
            new["libraries"][name]["zipAligned"] = not expected
        self.assertEqual("REGRESSION", compare_native(new, old, False)["zipAligned"]["status"])

    def test_replaced_library_or_dropped_abi_is_not_waived(self):
        old = load("baseline/native.json")["release"]
        for modern in (False, True):
            new = deepcopy(old)
            new["libraries"] = {k:v for k,v in new["libraries"].items() if "arm64-v8a" not in k}
            with self.assertRaises(ValueError):
                compare_native(new, old, modern)
        new = deepcopy(old)
        next(iter(new["libraries"].values()))["sha256"] = "replacement"
        with self.assertRaises(ValueError):
            compare_native(new, old, False)

    def test_modern_cannot_inherit_legacy_exceptions(self):
        old = load("baseline/native.json")["release"]
        for current in compare_native(old, old, True).values():
            self.assertEqual("REGRESSION", current["status"])

    def test_missing_and_skipped_tests_fail(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            with self.assertRaises(ValueError):
                tests(root, ["A.x"])
            (root / "TEST-one.xml").write_text(
                '<testsuite><testcase classname="A" name="x"><skipped/></testcase></testsuite>')
            with self.assertRaises(ValueError):
                tests(root, ["A.x"])

    def test_lint_replacement_same_severity_and_location(self):
        with TemporaryDirectory() as tmp:
            path = Path(tmp) / "lint.xml"
            template = '<issues><issue id="A" severity="Warning" message="{}"/></issues>'
            path.write_text(template.format("old"))
            old = lint(path)
            path.write_text(template.format("new"))
            self.assertTrue(lint(path) - Counter(old))

    def test_lint_cache_paths_do_not_change_registry_identity(self):
        with TemporaryDirectory() as tmp:
            path = Path(tmp) / "lint.xml"
            template = '<issues><issue id="ObsoleteLintCustomCheck" severity="Warning" message="old"><location file="{}/jars/lint.jar"/></issue></issues>'
            path.write_text(template.format("/Users/test/.gradle/appcompat-1.2.0"))
            old = lint(path)
            path.write_text(template.format("/home/runner/.gradle/appcompat-1.2.0"))
            self.assertEqual(old, lint(path))
            path.write_text(template.format("/home/runner/.gradle/other-library-1.0"))
            self.assertTrue(lint(path) - Counter(old))

    def test_rgb_delta_is_visible_even_when_alpha_is_identical(self):
        with TemporaryDirectory() as tmp:
            a, b = [Path(tmp) / name for name in ("a.png", "b.png")]
            Image.new("RGBA", (12, 12), "red").save(a)
            Image.new("RGBA", (12, 12), "blue").save(b)
            for exact in (False, True):
                self.assertEqual("REGRESSION", compare(a, b, exact)["status"])


if __name__ == "__main__":
    unittest.main()
