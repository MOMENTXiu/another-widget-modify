"""Baseline storage/manifest contracts and legacy implementation tripwires."""
import csv
import re
import xml.etree.ElementTree as ET
from pathlib import Path
from evidence import load

SRC = Path("app/src/main")
PKG = "com.tommasoberlose.anotherwidget"
CODE = SRC / "java" / PKG.replace(".", "/")
A = "{http://schemas.android.com/apk/res/android}"


def require(ok, detail):
    if not ok:
        raise ValueError(detail)


def settings(legacy=True):
    with open("spec/settings.tsv") as stream:
        rows = list(csv.DictReader(stream, delimiter="\t", quoting=csv.QUOTE_NONE))
    require(len(rows) == 117, "Expected 117 settings")
    ids = {row["id"] for row in rows}
    require(ids == {f"AW-{i:03}" for i in range(1, 118)}, "ID set changed")
    for field in ["key", "property"]:
        require(len({row[field] for row in rows}) == 117, field)
    scenarios = Path("spec/ACCEPTANCE.md").read_text()
    for r in rows:
        require(all(v for k, v in r.items() if k != "default"), r["id"])
        require(set(r["related"].split(",")) <= ids, r["id"])
        require("| " + r["acceptance"].split("/")[1] + " |" in scenarios, r["acceptance"])
        require(r["scope"] == "global" and r["persistence"] == "Preferences.xml", r["id"])
    require(sum(r["backup"] == "included" for r in rows) == 81, "Auto export")
    require({r["property"] for r in rows if r["backup"] == "manual"} ==
            {"customLocationLon", "customLocationLat"}, "Manual export")
    if legacy:
        declarations = {l.strip() for l in (CODE / "global/Preferences.kt").read_text().splitlines()
                        if l.strip().startswith("var ")}
        require(declarations == {r["declaration"] for r in rows}, "Legacy storage declaration drift")
        for r in rows:
            require(f'var {r["property"]} by {r["type"]}Pref(' in r["declaration"], r["id"])
            key = re.search(r'key = "([^"]+)"', r["declaration"])
            require((key[1] if key else r["property"]) == r["key"], r["id"])


def widgets(legacy=True):
    receivers = {r.get(A+"name"): r for r in ET.parse(SRC / "AndroidManifest.xml").iter("receiver")}
    for provider, xml, width, cells, resize in [
        ("MainWidget", "the_widget_info", 250, 4, "vertical|horizontal"),
        ("WideWidget", "wide_widget_info", 340, 5, "vertical")
    ]:
        r = receivers[".ui.widgets." + provider]
        require(r.get(A+"exported") == "false", provider)
        require(any(a.get(A+"name") == "android.appwidget.action.APPWIDGET_UPDATE"
                    for a in r.iter("action")), provider)
        require(any(m.get(A+"name") == "android.appwidget.provider" and
                    m.get(A+"resource") == "@xml/"+xml for m in r.iter("meta-data")), provider)
        root = ET.parse(SRC / "res/xml" / (xml + ".xml")).getroot()
        expected = dict(minWidth=f"{width}dp", minResizeWidth=f"{width}dp", minHeight="30dp",
                        targetCellWidth=str(cells), targetCellHeight="1", minResizeHeight="30dp",
                        configure=PKG+".ui.activities.MainActivity", resizeMode=resize,
                        widgetCategory="home_screen", updatePeriodMillis="86400000")
        for key, value in expected.items():
            require(root.get(A+key) == value, (provider, key))
    if not legacy:
        return
    for renderer in ("StandardWidget", "AlignedWidget"):
        text = (CODE / f"ui/widgets/{renderer}.kt").read_text()
        require(re.search(r'getBroadcast\(\s*context,\s*appWidgetId,\s*IntentHelper\.'
                          r'getWidgetUpdateIntent\(context, intArrayOf\(appWidgetId\)\),\s*'
                          r'PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE', text),
                renderer + " instance click identity")
    for path, tokens in {
        "ui/widgets/MainWidget": ["WideWidget : MainWidget()", "if (ids.isEmpty())",
          "getAppWidgetIds(ComponentName(context, MainWidget::class.java))",
          "getAppWidgetIds(ComponentName(context, WideWidget::class.java))",
          "for (appWidgetId in appWidgetIds)", "if (getWidgetIds(context).isEmpty())"],
        "ui/activities/MainActivity": ['MainWidget.updateWidget(this, "widget_added")', "RESULT_OK"],
        "receivers/WeatherReceiver": ["removeUpdates(context)", "if (Preferences.showWeather)",
            "setRepeating(", "AlarmManager.RTC", "0 -> 30", "1 -> 60", "2 -> 60L * 3",
            "3 -> 60L * 6", "4 -> 60L * 12", "5 -> 60L * 24"],
        "receivers/LocationChangeReceiver": ["System.currentTimeMillis() + Constants.LOCATION_CHECK_INTERVAL_MS",
            "if (Preferences.showWeather)", "setRepeating(", "AlarmManager.RTC"]
    }.items():
        source = (CODE / (path + ".kt")).read_text()
        for token in tokens:
            require(token in source, (path, token))


def inventory():
    tests = load("baseline/tests.json")
    for root, group in [("test", "jvm"), ("androidTest", "device")]:
        names = []
        for path in Path("app/src", root).rglob("*.kt"):
            text = path.read_text()
            names.extend(re.findall(r"@Test\s+fun\s+`?([^(\n`]+)", text))
        require(all(t.split(".", 4)[-1] in names for t in tests[group]), group + " missing tests")


if __name__ == "__main__":
    settings()
    widgets()
    inventory()
    print("PASS: settings, providers, routing, scheduling and test inventory")
