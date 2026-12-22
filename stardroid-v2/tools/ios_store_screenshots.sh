#!/bin/sh
# Captures App Store screenshots on a simulator; see docs/play-store-screenshots.md.
set -eu
[ $# -eq 2 ] || { echo "usage: $0 <simulator-udid> <testShots|testSunset|testNight|testTonight|testMoonGrouping>" >&2; exit 2; }
udid=$1
test=$2
cd "$(dirname "$0")/../ios/SkyMap"
out=$(mktemp -d)
bundle=io.penterakt.skymap.dev

xcodegen -q
xcrun simctl boot "$udid" 2>/dev/null || true
xcrun simctl bootstatus "$udid" >/dev/null
xcrun simctl status_bar "$udid" override --time 9:41 --batteryState charged --batteryLevel 100 \
  --wifiBars 3
xcodebuild -project SkyMap.xcodeproj -scheme SkyMap -destination "id=$udid" \
  -derivedDataPath build build-for-testing -quiet
xcrun simctl uninstall "$udid" $bundle 2>/dev/null || true
xcrun simctl install "$udid" build/Build/Products/Debug-iphonesimulator/SkyMap.app
xcrun simctl privacy "$udid" grant location $bundle

# 16.67 is the solar hour of the twilight shot.
longitude=$(python3 -c "import datetime as d; n = d.datetime.now(d.timezone.utc)
print(round(((16.67 - (n.hour + (n.minute + 3) / 60)) * 15 + 180) % 360 - 180, 3))")
location="51.5074,$longitude"
# Where the Moon grouping is rising at the moment that test travels to.
[ "$test" = testMoonGrouping ] && location="5.0,134.5"
# The simulator's clock is UTC and the Tonight sheet shows times in it, so use London.
[ "$test" = testTonight ] && location="51.5074,-0.1278"
# The app only picks up a simulated fix that arrives while it is running.
(while true; do xcrun simctl location "$udid" set "$location"; sleep 3; done) &
loop=$!
trap 'kill $loop 2>/dev/null; xcrun simctl status_bar "$udid" clear' EXIT

status=0
TEST_RUNNER_STORE_SCREENSHOTS=1 xcodebuild -project SkyMap.xcodeproj -scheme SkyMap \
  -destination "id=$udid" -derivedDataPath build \
  -only-testing:"SkyMapUITests/StoreScreenshotTests/$test" \
  -resultBundlePath "$out/result.xcresult" test-without-building -quiet || status=$?
xcrun xcresulttool export attachments --path "$out/result.xcresult" --output-path "$out/shots"
echo "Screenshots (see manifest.json for names): $out/shots"
exit $status
