// خدمة صغيرة تعمل بصلاحية ADB عن طريق Shizuku
package com.lofi.gamespace.shell;

interface IShellService {
    // رقم محجوز من Shizuku لإيقاف الخدمة
    void destroy() = 16777114;
    // ينفّذ أمرًا واحدًا ويعيد: رقم النتيجة في السطر الأول ثم المخرجات
    String run(in String[] command) = 1;
    // أزرار اللعب: فتح شاشة اللمس (يعيد "ok" أو سبب الفشل)، ثم ضغط ورفع
    String openTouch() = 2;
    void touch(int finger, boolean down, float u, float v, int rotation) = 3;
    void closeTouch() = 4;
}
