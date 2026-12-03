package com.java.myapplication.data

import android.content.Context

/**
 * 引导完成记录与独立的暂停门闩。
 *
 * 旧版的 done 原样保留；首次用户即使还没来得及显示 Compose，也必须阻止
 * Application / 广播启动计时。再次打开引导则由 pending 跨设置页往返和进程死亡保持暂停。
 */
object OnboardingStore {
    private const val PREFS = "eye_care_onboarding"
    private const val KEY_DONE = "onboarding_done"
    private const val KEY_PENDING = "setup_pending"
    private const val KEY_PAUSED_AT = "setup_paused_at"
    private const val KEY_PAUSED_SCREEN_ON = "setup_paused_screen_on"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isDone(context: Context): Boolean = prefs(context).getBoolean(KEY_DONE, false)

    internal fun setupState(context: Context): SetupState {
        val p = prefs(context)
        return SetupState(
            done = p.getBoolean(KEY_DONE, false),
            pending = p.getBoolean(KEY_PENDING, false),
            pausedAt = p.getLong(KEY_PAUSED_AT, -1L),
            pausedScreenOn = p.getBoolean(KEY_PAUSED_SCREEN_ON, false)
        )
    }

    fun isSetupPending(context: Context): Boolean = setupState(context).isPending

    /** 必须先写门闩，再冻结计时；中间被杀也能按 pausedAt 截断墙钟差。 */
    internal fun beginSetup(context: Context, at: Long, screenOn: Boolean): Boolean {
        val next = setupState(context).begin(at, screenOn)
        return prefs(context).edit()
            .putBoolean(KEY_PENDING, true)
            .putLong(KEY_PAUSED_AT, next.pausedAt)
            .putBoolean(KEY_PAUSED_SCREEN_ON, next.pausedScreenOn)
            .commit()
    }

    /** 仅由 EyeTimer 在冻结状态已同步落盘后释放，避免跨文件恢复时补算引导时间。 */
    internal fun finishSetup(context: Context, completed: Boolean): Boolean {
        val next = setupState(context).finish(completed) ?: return false
        return prefs(context).edit()
            .putBoolean(KEY_DONE, next.done)
            .putBoolean(KEY_PENDING, false)
            .remove(KEY_PAUSED_AT)
            .remove(KEY_PAUSED_SCREEN_ON)
            .commit()
    }

}

/** 独立于 Android 的引导转换，用于验证首次退出及恢复边界。 */
internal data class SetupState(
    val done: Boolean = false,
    val pending: Boolean = false,
    val pausedAt: Long = -1L,
    val pausedScreenOn: Boolean = false
) {
    val isPending: Boolean get() = !done || pending

    fun begin(at: Long, screenOn: Boolean): SetupState {
        val alreadyStarted = isPending && pausedAt > 0L
        return copy(
            pending = true,
            pausedAt = if (alreadyStarted) pausedAt else at,
            pausedScreenOn = if (alreadyStarted) pausedScreenOn else screenOn
        )
    }

    fun finish(completed: Boolean): SetupState? {
        if (!completed && !done) return null
        return copy(done = done || completed, pending = false, pausedAt = -1L)
    }
}
