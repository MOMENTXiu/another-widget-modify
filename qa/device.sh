#!/usr/bin/env bash
# Use an empty, temporary AVD. The reference is built from Git in a separate directory.
set -euo pipefail
: "${ANDROID_SERIAL:?Set ANDROID_SERIAL to the fresh emulator}"
: "${ANDROID_HOME:?Set ANDROID_HOME}"
export PYTHONDONTWRITEBYTECODE=1
gradle=(./gradlew --max-workers=3)
if [[ ${1:-} == --offline ]]; then gradle+=(--offline); fi
root=$PWD
tmp=$(mktemp -d)
echo "Reference build directory: $tmp"
python3 qa/snapshot.py "$tmp/reference"
(
  cd "$tmp/reference"
  python3 "$root/qa/prepare.py"
  "${gradle[@]}" :app:assembleDebug
)
"${gradle[@]}" :app:assembleDebugAndroidTest :app:assembleDebug
tests=app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
cp "$tests" "$tmp/test.apk"
if [[ ${POLICY:-legacy} == legacy ]]; then
  # Same-code higher-version control, separate from the reference build.
  "${gradle[@]}" -I qa/upgrade.gradle :app:assembleDebug
fi
report="build/runtime-$ANDROID_SERIAL"
python3 qa/runtime.py "$ANDROID_SERIAL" \
  "$tmp/reference/app/build/outputs/apk/debug/app-debug.apk" "$tmp/test.apk" \
  app/build/outputs/apk/debug/app-debug.apk "$report"
python3 qa/visual.py "$report"
