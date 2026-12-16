"""Only in an isolated checkout. Never replace local credentials."""
import json
from pathlib import Path

files = {
    "apikey.properties": 'GOOGLE_API_KEY="anything"\n',
    "app/google-services.json": json.dumps({
        "project_info": {"project_number": "1", "project_id": "phase0"},
        "client": [{"client_info": {"mobilesdk_app_id": "1:1:android:1",
                                    "android_client_info": {"package_name": "cc.hikamous.anotherwidget"}},
                    "api_key": [{"current_key": "anything"}]}]
    }) + "\n"
}
if not Path("app/build.gradle").is_file() or any(Path(f).exists() for f in files):
    raise SystemExit("Expected a clean disposable checkout without local credentials")
for name, data in files.items():
    with open(name, "x") as stream:
        stream.write(data)
