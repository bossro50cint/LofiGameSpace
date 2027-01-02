#!/usr/bin/env bash
# يعمل داخل GitHub Actions على محاكي أندرويد 13
set -e
mkdir -p results
status=0

run_tests() {
    local code=0
    bash gradlew :app:connectedDebugAndroidTest --stacktrace \
        "-Pandroid.testInstrumentationRunnerArguments.class=$2" || code=$?
    cp -r app/build/outputs/androidTest-results "results/$1" || true
    return $code
}

# ملف APK النهائي يجب أن يثبَّت فوق النسخة 9 التي عند المستخدمين، وعلى هاتف نظيف
bash gradlew :app:assembleRelease
apk=app/build/outputs/apk/release/app-release.apk
gh release download build-9 -p '*.apk' -O "$RUNNER_TEMP/old.apk"
{ adb install "$RUNNER_TEMP/old.apk" && adb install -r "$apk" && echo "update over build 9: ok"; } \
    > results/install.txt 2>&1 || status=1
adb uninstall com.lofi.gamespace
{ adb install "$apk" && echo "clean install: ok"; } >> results/install.txt 2>&1 || status=1
adb uninstall com.lofi.gamespace
cat results/install.txt

# 1) التطبيق على هاتف بإعداداته العادية
run_tests normal com.lofi.gamespace.SmokeTest || status=1

# 2) مزايا Shizuku. نوافذ التطبيقات لا تسري إلا بعد إعادة التشغيل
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
run_tests shizuku com.lofi.gamespace.BoostTest || status=1

# 3) للعلم فقط: هل تعمل اللقطة والتسجيل عندما تكون النوافذ مفعّلة؟
run_tests windows-capture 'com.lofi.gamespace.SmokeTest#screenshotAndRecording' ||
    echo "screenshot or recording failed with app windows enabled" > results/windows-capture.txt

adb pull /data/local/tmp/shots results/ || true
adb logcat -d -s AndroidRuntime:E > results/crashes.txt || true
adb logcat -d -s LofiTestGame:I > results/game.txt || true
exit $status
