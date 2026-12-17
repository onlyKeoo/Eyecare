package com.java.myapplication

import com.java.myapplication.data.AppSettings
import com.java.myapplication.data.BottomBarStyle
import com.java.myapplication.data.InstallTimes
import com.java.myapplication.data.SettingsDefaults
import com.java.myapplication.data.ThemeMode
import com.java.myapplication.notify.RestSoundSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsDefaultsTest {
    @Test
    fun `empty storage and matching positive package times use new defaults`() {
        val settings = SettingsDefaults.forFirstUse(InstallTimes(123L, 123L), false).settings
        assertEquals(5, settings.overdueRemindMinutes)
        assertFalse(settings.autoFullScreen)
        assertFalse(settings.restEndSoundVibrate)
        assertFalse(settings.returnToAppAfterRest)
    }

    @Test
    fun `fresh defaults leave other settings unchanged`() {
        val settings = SettingsDefaults.forFirstUse(InstallTimes(123L, 123L), false).settings
        assertEquals(20, settings.workMinutes)
        assertEquals(20, settings.restSeconds)
        assertEquals(60, settings.dailyGoalMinutes)
        assertTrue(settings.restEndSoundEnabled)
        assertEquals(RestSoundSource.SYSTEM_RINGTONE, settings.restEndSoundSource)
        assertFalse(settings.dndEnabled)
        assertEquals(12 * 60, settings.dndStartMinute)
        assertEquals(14 * 60, settings.dndEndMinute)
        assertEquals(ThemeMode.SYSTEM, settings.themeMode)
        assertEquals(BottomBarStyle.DEFAULT, settings.bottomBarStyle)
        assertTrue(settings.blurBottomBar)
    }

    @Test
    fun `same-code replacement with empty settings keeps implicit legacy defaults`() {
        // 两个时间来自包管理器；不依赖版本码是否变化。
        assertLegacy(SettingsDefaults.forFirstUse(InstallTimes(123L, 124L), false).settings)
    }

    @Test
    fun `restored old writes outweigh matching package times`() {
        assertLegacy(SettingsDefaults.forFirstUse(InstallTimes(123L, 123L), true).settings)
    }

    @Test
    fun `missing or inconsistent evidence retains implicit legacy defaults`() {
        assertLegacy(SettingsDefaults.forFirstUse(null, false).settings)
        assertLegacy(SettingsDefaults.forFirstUse(InstallTimes(123L, 123L), null).settings)
        assertLegacy(SettingsDefaults.forFirstUse(InstallTimes(0L, 0L), false).settings)
        assertLegacy(SettingsDefaults.forFirstUse(InstallTimes(-1L, -1L), false).settings)
        assertLegacy(SettingsDefaults.forFirstUse(InstallTimes(124L, 123L), false).settings)
    }

    @Test
    fun `stored profile restores defaults across app restarts or later updates`() {
        val fresh = SettingsDefaults.forFirstUse(InstallTimes(123L, 123L), false)
        val legacy = SettingsDefaults.forFirstUse(InstallTimes(123L, 124L), false)
        assertEquals(5, SettingsDefaults.fromStoredProfile(fresh.storedProfile).settings.overdueRemindMinutes)
        assertLegacy(SettingsDefaults.fromStoredProfile(legacy.storedProfile).settings)
        assertLegacy(SettingsDefaults.fromStoredProfile("unknown").settings)
        assertLegacy(SettingsDefaults.fromStoredProfile(null).settings)
    }

    private fun assertLegacy(settings: AppSettings) {
        assertEquals(2, settings.overdueRemindMinutes)
        assertTrue(settings.autoFullScreen)
        assertTrue(settings.restEndSoundVibrate)
        assertTrue(settings.returnToAppAfterRest)
        assertTrue(settings.restEndSoundEnabled)
    }
}
