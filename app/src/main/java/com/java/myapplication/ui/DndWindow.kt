package com.java.myapplication.ui

import com.java.myapplication.data.AppSettings
import com.java.myapplication.data.StatsStore

/**
 * 免打扰时段判断（v2.3 新增）。
 *
 * 复用提醒状态机与接收器中的同一套判断逻辑，避免出现不一致。
 */
object DndWindow {
    fun isActiveAt(settings: AppSettings, at: Long = System.currentTimeMillis()): Boolean =
        isInDndWindow(settings, StatsStore.minuteOfDay(at))

    /** 闹钟延迟时，同时看原定时刻与实际送达时刻；免打扰期间的提醒不在结束后补发。 */
    internal fun suppresses(settings: AppSettings, at: Long, dueAt: Long): Boolean =
        isActiveAt(settings, at) || (dueAt in 1..at && isActiveAt(settings, dueAt))


    /**
     * 当前是否落在免打扰时段内。
     *
     * 支持跨午夜（如 23:00 - 07:00）；起止相等视为「不启用」，避免误静音全天。
     *
     * @param settings  用户设置
     * @param minuteOfDay 当前时刻「当天 0 点起的分钟数」(0..1439)
     */
    fun isInDndWindow(settings: AppSettings, minuteOfDay: Int): Boolean {
        if (!settings.dndEnabled) return false
        val s = settings.dndStartMinute
        val e = settings.dndEndMinute
        if (s == e) return false
        return if (s < e) minuteOfDay in s until e
        else minuteOfDay >= s || minuteOfDay < e
    }
}