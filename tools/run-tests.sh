#!/usr/bin/env bash
# يعمل داخل GitHub Actions على محاكي أندرويد 13
set -e

# نوافذ التطبيقات لا تسري إلا بعد إعادة التشغيل
adb shell settings put global enable_freeform_support 1
adb shell settings put global force_resizable_activities 1
adb reboot
sleep 10
adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 5; done
sleep 30
adb shell input keyevent 82

# تطبيق Shizuku الحقيقي من صفحته الرسمية، ونشغّله كما يفعل ADB
gh release download v13.6.0 -R RikkaApps/Shizuku -p '*.apk' -O "$RUNNER_TEMP/shizuku.apk"
adb install "$RUNNER_TEMP/shizuku.apk"
lib=$(adb shell pm path moe.shizuku.privileged.api | head -1 | tr -d '\r' | sed 's/^package://; s/base\.apk$//')
adb shell "${lib}lib/x86_64/libshizuku.so"

bash gradlew :testgame:installDebug

set +e
bash gradlew :app:connectedDebugAndroidTest --stacktrace
status=$?
mkdir -p results
adb pull /data/local/tmp/shots results/ || true
adb logcat -d -s AndroidRuntime:E > results/crashes.txt || true
adb logcat -d -s LofiTestGame:I > results/game.txt || true
cp -r app/build/outputs/androidTest-results results/ || true
exit $status
