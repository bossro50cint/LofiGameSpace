// خدمة صغيرة تعمل بصلاحية ADB عن طريق Shizuku
package com.lofi.gamespace.shell;

interface IShellService {
    // رقم محجوز من Shizuku لإيقاف الخدمة
    void destroy() = 16777114;
    // ينفّذ أمرًا واحدًا ويعيد: رقم النتيجة في السطر الأول ثم المخرجات
    String run(in String[] command) = 1;
}
