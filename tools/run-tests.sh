#!/usr/bin/env bash
# يعمل داخل GitHub Actions على محاكي أندرويد 13
bash gradlew connectedDebugAndroidTest --stacktrace
status=$?
mkdir -p results
adb pull /data/local/tmp/shots results/ || true
adb logcat -d -s AndroidRuntime:E > results/crashes.txt || true
cp -r app/build/outputs/androidTest-results results/ || true
exit $status
