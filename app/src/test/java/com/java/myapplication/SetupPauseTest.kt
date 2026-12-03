package com.java.myapplication

import com.java.myapplication.data.SetupState
import com.java.myapplication.data.TimerState
import com.java.myapplication.timer.SetupPause
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupPauseTest {
    @Test
    fun `首次未展示 UI 也必须暂停 旧 done 不强迫重走`() {
        assertTrue(SetupState().isPending)
        assertFalse(SetupState(done = true).isPending)
    }

    @Test
    fun `首次未完成关闭仍保持暂停 完成才解除`() {
        val first = SetupState().begin(10_000L, screenOn = true)
        assertNull(first.finish(completed = false))
        assertTrue(first.isPending)
        val finished = first.finish(completed = true)!!
        assertTrue(finished.done)
        assertFalse(finished.isPending)
    }

    @Test
    fun `旧用户再次进入关闭恢复且不丢 done`() {
        val reopened = SetupState(done = true).begin(10_000L, screenOn = true)
        assertTrue(reopened.isPending)
        val closed = reopened.finish(completed = false)!!
        assertTrue(closed.done)
        assertFalse(closed.isPending)
    }

    @Test
    fun `权限设置往返或重建不能覆盖初始暂停时刻`() {
        val beforeSettings = SetupState(done = true).begin(10_000L, screenOn = true)
        val afterSettings = beforeSettings.begin(3_600_000L, screenOn = false)
        assertEquals(10_000L, afterSettings.pausedAt)
        assertTrue(afterSettings.pausedScreenOn)
    }

    @Test
    fun `写入门闩后进程死亡并息屏 按进入引导时屏幕状态结算`() {
        val entered = SetupState(done = true).begin(11_000L, screenOn = true)
        val reconstructed = entered.begin(99_000L, screenOn = false)
        val beforeFreeze = TimerState(workAccumMs = 60_000L, screenOnAt = 1_000L)
        val recovered = SetupPause.freeze(beforeFreeze, reconstructed.pausedAt, reconstructed.pausedScreenOn)
        assertEquals(70_000L, recovered.workAccumMs)
        assertEquals(-1L, recovered.screenOnAt)
    }

    @Test
    fun `进入引导冻结已有累计而不关闭提醒或丢超时状态`() {
        val working = TimerState(
            workAccumMs = 60_000L,
            screenOnAt = 1_000L,
            awaitingRest = true,
            overdueCounting = true,
            overdueRecordedMs = 5_000L,
            tipIndex = 3,
            accumGeneration = 7L
        )
        val paused = SetupPause.freeze(working, 11_000L, screenOn = true)
        assertEquals(70_000L, paused.workAccumMs)
        assertEquals(-1L, paused.screenOnAt)
        assertTrue(paused.reminderEnabled)
        assertTrue(paused.awaitingRest)
        assertFalse(paused.overdueCounting)
        assertEquals(5_000L, paused.overdueRecordedMs)
        assertEquals(3, paused.tipIndex)
        assertEquals(7L, paused.accumGeneration)
    }

    @Test
    fun `门闩写入后进程死亡恢复只结算到引导开始时刻`() {
        val setup = SetupState(done = true).begin(11_000L, screenOn = true)
        val beforeFreezeWasPersisted = TimerState(workAccumMs = 60_000L, screenOnAt = 1_000L)
        val recovered = SetupPause.freeze(beforeFreezeWasPersisted, setup.pausedAt, screenOn = true)
        assertEquals(70_000L, recovered.workAccumMs)
        // 任意数量的 onResume 或闹钟补投都不能继续增加累计。
        assertEquals(recovered, SetupPause.freeze(recovered, setup.pausedAt, screenOn = true))
    }

    @Test
    fun `原关闭提醒的用户完成后也保持关闭`() {
        val disabled = TimerState(reminderEnabled = false, workAccumMs = 40_000L)
        val resumed = SetupPause.prepareResume(SetupPause.freeze(disabled, 10_000L, true), 90_000L)
        assertFalse(resumed.reminderEnabled)
        assertEquals(40_000L, resumed.workAccumMs)
    }

    @Test
    fun `已息屏或未来时间戳不补算错误墙钟差`() {
        val stale = TimerState(workAccumMs = 40_000L, screenOnAt = 1_000L)
        assertEquals(40_000L, SetupPause.freeze(stale, 20_000L, screenOn = false).workAccumMs)
        assertEquals(40_000L, SetupPause.freeze(stale, 500L, screenOn = true).workAccumMs)
    }

    @Test
    fun `跨天完成前保留累计并清理陈旧息屏时刻避免误归零`() {
        val paused = TimerState(workAccumMs = 40_000L, offAt = 1_000L, accumStartWallMs = 1_000L)
        val resumed = SetupPause.prepareResume(paused, 86_410_000L)
        assertEquals(40_000L, resumed.workAccumMs)
        assertEquals(-1L, resumed.screenOnAt)
        assertEquals(-1L, resumed.offAt)
        assertEquals(86_410_000L, resumed.accumStartWallMs)
    }

    @Test
    fun `恢复安全状态写入后死亡 即使门闩仍在也不会补算引导时间`() {
        val setup = SetupState(done = true).begin(10_000L, screenOn = true)
        val paused = TimerState(workAccumMs = 40_000L, accumStartWallMs = 1_000L)
        val safeOnDisk = SetupPause.prepareResume(paused, 86_410_000L)
        val recovered = SetupPause.freeze(safeOnDisk, setup.pausedAt, screenOn = true)
        assertEquals(40_000L, recovered.workAccumMs)
        assertEquals(-1L, recovered.screenOnAt)
        assertTrue(setup.isPending)
        assertFalse(setup.finish(completed = false)!!.isPending)
    }

    @Test
    fun `已有休息不被暂停或完成引导的状态转换中断`() {
        val resting = TimerState(phaseResting = true, restStart = 20_000L, workAccumMs = 40_000L)
        assertEquals(resting, SetupPause.freeze(resting, 30_000L, screenOn = true))
        assertEquals(resting, SetupPause.prepareResume(resting, 90_000L))
    }
}
