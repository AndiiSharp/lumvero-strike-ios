#!/bin/bash
# Build, test, screenshot, and record Lumvero Strike on the iOS Simulator.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="$ROOT/strike/ci-out"
DD="$ROOT/strike/ci-derived"
BUILD_NR="${BUILD_NR:-1}"
mkdir -p "$OUT/screenshots" "$OUT/frames" "$OUT/logs"
exec > >(tee -a "$OUT/logs/run.log") 2>&1

echo "BUILD_NR=$BUILD_NR"
xcodebuild -version | head -2

cd "$ROOT"
if command -v swiftlint >/dev/null 2>&1; then
  swiftlint --strict
else
  echo "swiftlint missing"
  exit 1
fi

cd "$ROOT/strike"
xcodegen generate
xcodebuild -list -project LumveroStrike.xcodeproj
cd "$ROOT"

UDID="$(xcrun simctl list devices available -j | python3 "$ROOT/strike/ci/pick_sim.py")"
echo "SIMULATOR_UDID=$UDID"
xcrun simctl boot "$UDID" || true
xcrun simctl bootstatus "$UDID" -b
xcrun simctl ui "$UDID" orientation landscapeLeft || true
xcrun simctl status_bar "$UDID" override \
  --time "9:41" --batteryState charged --batteryLevel 100 \
  --cellularMode active --cellularBars 4 --wifiMode active --wifiBars 3 || true

SIGN=(CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY="" CURRENT_PROJECT_VERSION="$BUILD_NR" MARKETING_VERSION=1.0)

echo "Generic simulator build"
xcodebuild \
  -project "$ROOT/strike/LumveroStrike.xcodeproj" \
  -scheme LumveroStrike \
  -destination 'generic/platform=iOS Simulator' \
  -derivedDataPath "$DD" \
  -configuration Debug \
  build \
  "${SIGN[@]}" \
  | tee "$OUT/logs/xcodebuild-generic.log"

echo "XCTest on the simulator"
set +e
xcodebuild \
  -project "$ROOT/strike/LumveroStrike.xcodeproj" \
  -scheme LumveroStrike \
  -destination "platform=iOS Simulator,id=$UDID" \
  -derivedDataPath "$DD" \
  -resultBundlePath "$OUT/TestResults.xcresult" \
  -parallel-testing-enabled NO \
  test \
  "${SIGN[@]}" \
  | tee "$OUT/logs/xcodebuild-test.log"
TEST_STATUS=$?
set -e
grep -E "TEST (SUCCEEDED|FAILED)|Executed [0-9]+ test" "$OUT/logs/xcodebuild-test.log" \
  | tee "$OUT/logs/test-summary.txt" || true

APP="$DD/Build/Products/Debug-iphonesimulator/LumveroStrike.app"
if [ ! -d "$APP" ]; then
  APP="$(find "$DD/Build/Products" -type d -name 'LumveroStrike.app' | head -1)"
fi
if [ ! -d "$APP" ]; then
  echo "Simulator app missing"
  exit 1
fi
if [ ! -f "$APP/Assets.car" ]; then
  echo "Assets.car missing from the app bundle"
  find "$APP" -maxdepth 2 -print
  exit 1
fi
ditto -c -k --keepParent "$APP" "$OUT/LumveroStrike-simulator.app.zip"
xcrun simctl install "$UDID" "$APP"

landscape() {
  xcrun simctl ui "$UDID" orientation landscapeRight || xcrun simctl ui "$UDID" orientation landscapeLeft || true
}

shoot() {
  local name="$1"
  local seconds="$2"
  shift 2
  xcrun simctl terminate "$UDID" digital.lumvero.strike >/dev/null 2>&1 || true
  sleep 1
  landscape
  echo "$(xcrun simctl launch "$UDID" digital.lumvero.strike "$@")"
  sleep "$seconds"
  landscape
  sleep 1
  xcrun simctl io "$UDID" screenshot "$OUT/screenshots/${name}.png"
  local data
  data="$(xcrun simctl get_app_container "$UDID" digital.lumvero.strike data 2>/dev/null || true)"
  if [ -n "${data}" ] && [ -f "$data/Documents/frame.png" ]; then
    cp "$data/Documents/frame.png" "$OUT/frames/${name}.png" || true
  fi
}

DE=(-AppleLanguages "(de)" -AppleLocale "de_DE")
EN=(-AppleLanguages "(en)" -AppleLocale "en_US")
SHOT_STATUS=0
shoot home-de 6 "${DE[@]}" || SHOT_STATUS=1
shoot loadout-de 4 "${DE[@]}" "lumvero-route=screen=loadout" || SHOT_STATUS=1
shoot profile-de 4 "${DE[@]}" "lumvero-route=screen=profile" || SHOT_STATUS=1
shoot settings-de 4 "${DE[@]}" "lumvero-route=screen=settings" || SHOT_STATUS=1
shoot about-de 4 "${DE[@]}" "lumvero-route=screen=about" || SHOT_STATUS=1
shoot tutorial-de 6 "${DE[@]}" "lumvero-route=screen=tutorial,dump=1" || SHOT_STATUS=1
shoot home-en 5 "${EN[@]}" || SHOT_STATUS=1

for mode in gefecht objekt deathmatch schwarm scharf; do
  for map in langhof ringgasse turmwerk kernhof bruchhalle firstgrat; do
    route="lumvero-route=screen=match,mode=${mode},map=${map},demo=1,dump=1"
    shoot "match-${mode}-${map}" 8 "${DE[@]}" "$route" || SHOT_STATUS=1
  done
done

echo "Gameplay video"
xcrun simctl terminate "$UDID" digital.lumvero.strike >/dev/null 2>&1 || true
landscape
xcrun simctl io "$UDID" recordVideo --codec=h264 --force "$OUT/gameplay.mp4" &
REC=$!
sleep 2
xcrun simctl launch "$UDID" digital.lumvero.strike "${DE[@]}" \
  "lumvero-route=screen=match,mode=gefecht,map=kernhof,demo=1" || SHOT_STATUS=1
sleep 18
kill -INT "$REC" || true
wait "$REC" || true

xcrun simctl spawn "$UDID" log show --last 4m --style compact \
  --predicate 'processImagePath CONTAINS "LumveroStrike"' \
  > "$OUT/logs/simulator.txt" || true

# simctl io captures the portrait panel even when the app is landscape.
# A 270 degree turn matches how the phone is held.
upright() {
  local png="$1"
  local height width
  height="$(sips -g pixelHeight "$png" | awk '/pixelHeight/ { print $2 }')"
  width="$(sips -g pixelWidth "$png" | awk '/pixelWidth/ { print $2 }')"
  if [ "${height:-0}" -gt "${width:-0}" ]; then
    sips -r 270 "$png" >/dev/null
  fi
}
for png in "$OUT/screenshots"/*.png "$OUT/frames"/*.png; do
  [ -f "$png" ] || continue
  upright "$png"
done
if ! command -v ffmpeg >/dev/null 2>&1; then
  HOMEBREW_NO_AUTO_UPDATE=1 brew install ffmpeg || true
fi
if command -v ffmpeg >/dev/null 2>&1 && [ -f "$OUT/gameplay.mp4" ]; then
  ffmpeg -y -i "$OUT/gameplay.mp4" -vf "transpose=2" -an "$OUT/gameplay-landscape.mp4" || true
  if [ -s "$OUT/gameplay-landscape.mp4" ]; then
    mv "$OUT/gameplay-landscape.mp4" "$OUT/gameplay.mp4"
  fi
fi

PNG_COUNT="$(find "$OUT/screenshots" -name '*.png' | wc -l | tr -d ' ')"
{
  echo "udid=$UDID"
  echo "build=$BUILD_NR"
  echo "test_status=$TEST_STATUS"
  echo "shot_status=$SHOT_STATUS"
  echo "png_count=$PNG_COUNT"
  echo "app=$APP"
  ls -lh "$OUT/screenshots" "$OUT/gameplay.mp4" "$OUT/LumveroStrike-simulator.app.zip" || true
} | tee "$OUT/logs/summary.txt"

if [ "$PNG_COUNT" -lt 37 ]; then
  echo "Expected at least 37 screenshots, got $PNG_COUNT"
  SHOT_STATUS=1
fi
if [ ! -s "$OUT/gameplay.mp4" ]; then
  echo "Missing gameplay video"
  SHOT_STATUS=1
fi

if [ "$TEST_STATUS" -ne 0 ] || [ "$SHOT_STATUS" -ne 0 ]; then
  exit 1
fi
echo "iOS CI green"
