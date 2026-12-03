package com.java.myapplication.timer

import com.java.myapplication.data.TimerState

/** 暂停只冻结用眼累计，不借用总开关，也不触碰正在进行的休息。 */
internal object SetupPause {
    fun freeze(state: TimerState, pausedAt: Long, screenOn: Boolean): TimerState {
        if (state.phaseResting) return state
        // begin 写门闩后可能被杀；只能结算到进入引导的时刻，不能用恢复时的 now。
        val elapsed = if (state.screenOnAt > 0L && screenOn && pausedAt >= state.screenOnAt) {
            pausedAt - state.screenOnAt
        } else 0L
        return state.copy(
            workAccumMs = state.workAccumMs + elapsed,
            screenOnAt = -1L,
            offAt = -1L,
            overdueCounting = false
        )
    }

    fun prepareResume(state: TimerState, at: Long): TimerState {
        if (state.phaseResting) return state
        // 先持久化不走动的安全状态，再解除门闩；若此时被杀，下一次恢复也只从当下起算。
        return state.copy(
            screenOnAt = -1L,
            offAt = -1L,
            accumStartWallMs = if (state.accumStartWallMs > 0L) at else -1L
        )
    }
}
