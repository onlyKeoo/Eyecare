package com.java.myapplication

import com.java.myapplication.data.AppSettings
import com.java.myapplication.ui.DndWindow
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 免打扰时段判断的纯逻辑测试（v2.3.6 新增）。
 *
 * 不需要 Context / 不需要真机，直接 `./gradlew testDebugUnitTest` 就能跑。
 * 重点覆盖两个最容易写错的地方：区间边界（含头不含尾）与跨午夜。
 */
class DndWindowTest {

    private fun settings(
        enabled: Boolean = true,
        start: Int,
        end: Int
    ) = AppSettings(
        dndEnabled = enabled,
        dndStartMinute = start,
        dndEndMinute = end
    )

    private fun hm(h: Int, m: Int) = h * 60 + m

    private fun wallTime(day: Int, hour: Int, minute: Int) =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun `系统延迟到免打扰结束后也不补发但下一个正常提醒可以发`() {
        val s = settings(start = hm(12, 0), end = hm(14, 0))
        assertTrue(DndWindow.suppresses(s, wallTime(5, 14, 0), wallTime(5, 13, 59)))
        assertFalse(DndWindow.suppresses(s, wallTime(5, 14, 5), wallTime(5, 14, 5)))
    }

    @Test
    fun `休息完成时间进入免打扰时静默 即便原定完成时不在其中`() {
        val s = settings(start = hm(12, 0), end = hm(14, 0))
        assertTrue(DndWindow.suppresses(s, wallTime(5, 12, 0), wallTime(5, 11, 59)))
    }

    @Test
    fun `跨午夜的旧提醒延迟至清晨不补发`() {
        val s = settings(start = hm(23, 0), end = hm(7, 0))
        assertTrue(DndWindow.suppresses(s, wallTime(6, 7, 0), wallTime(5, 23, 59)))
        assertFalse(DndWindow.suppresses(s, wallTime(6, 7, 5), wallTime(6, 7, 0)))
    }

    @Test
    fun `开关关闭时永远不在免打扰内`() {
        val s = settings(enabled = false, start = hm(12, 0), end = hm(14, 0))
        assertFalse(DndWindow.isInDndWindow(s, hm(12, 30)))
        assertFalse(DndWindow.isInDndWindow(s, hm(13, 59)))
    }

    @Test
    fun `普通区间含头不含尾`() {
        val s = settings(start = hm(12, 0), end = hm(14, 0))
        assertFalse("11:59 应在区间外", DndWindow.isInDndWindow(s, hm(11, 59)))
        assertTrue("12:00 是起点，应包含", DndWindow.isInDndWindow(s, hm(12, 0)))
        assertTrue("13:59 仍在区间内", DndWindow.isInDndWindow(s, hm(13, 59)))
        assertFalse("14:00 是终点，应排除", DndWindow.isInDndWindow(s, hm(14, 0)))
    }

    @Test
    fun `跨午夜区间判断正确`() {
        val s = settings(start = hm(23, 0), end = hm(7, 0))
        assertTrue("23:00 是起点", DndWindow.isInDndWindow(s, hm(23, 0)))
        assertTrue("23:30 在区间内", DndWindow.isInDndWindow(s, hm(23, 30)))
        assertTrue("00:30 在区间内", DndWindow.isInDndWindow(s, hm(0, 30)))
        assertTrue("06:59 在区间内", DndWindow.isInDndWindow(s, hm(6, 59)))
        assertFalse("07:00 是终点，应排除", DndWindow.isInDndWindow(s, hm(7, 0)))
        assertFalse("12:00 不在区间内", DndWindow.isInDndWindow(s, hm(12, 0)))
    }

    @Test
    fun `起止相等视为不启用`() {
        val s = settings(start = hm(12, 0), end = hm(12, 0))
        assertFalse(DndWindow.isInDndWindow(s, hm(12, 0)))
        assertFalse(DndWindow.isInDndWindow(s, hm(0, 0)))
        assertFalse(DndWindow.isInDndWindow(s, hm(23, 59)))
    }
}