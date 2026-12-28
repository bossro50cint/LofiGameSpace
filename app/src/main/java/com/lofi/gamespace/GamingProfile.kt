package com.lofi.gamespace

/**
 * ملف اللعب. يغيّر فقط ما يسمح به أندرويد: عدم الإزعاج والسطوع وإبقاء الشاشة مضاءة.
 * لا يغيّر سرعة المعالج ولا كرت الشاشة.
 */
enum class GamingProfile(
    val title: Int,
    val description: Int,
    val doNotDisturb: Boolean,
    val brightnessPercent: Int?,
    val keepScreenOn: Boolean,
    val statsIntervalMs: Long
) {
    PERFORMANCE(R.string.profile_performance, R.string.profile_performance_desc, true, 85, true, 2000L),
    BALANCED(R.string.profile_balanced, R.string.profile_balanced_desc, false, null, true, 3000L),
    BATTERY_SAVER(R.string.profile_saver, R.string.profile_saver_desc, false, 35, false, 10000L)
}
