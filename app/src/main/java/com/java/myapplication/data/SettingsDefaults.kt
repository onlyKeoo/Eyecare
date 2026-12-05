package com.java.myapplication.data

internal data class InstallTimes(val firstInstallTime: Long, val lastUpdateTime: Long)

internal enum class SettingsDefaults(val storedProfile: String, val settings: AppSettings) {
    FRESH(
        "fresh_v1",
        AppSettings()
    ),
    LEGACY(
        "legacy_v1",
        AppSettings(
            overdueRemindMinutes = 2,
            autoFullScreen = true,
            restEndSoundVibrate = true,
            returnToAppAfterRest = true
        )
    );

    companion object {
        /** 只有两类证据一致才启用新默认；同版本号覆盖安装也会改变更新时间。 */
        fun forFirstUse(times: InstallTimes?, hasPriorWrites: Boolean?): SettingsDefaults =
            if (hasPriorWrites == false && times != null && times.firstInstallTime > 0L &&
                times.firstInstallTime == times.lastUpdateTime
            ) FRESH else LEGACY

        /** 不识别的历史标记不等同于首次使用。 */
        fun fromStoredProfile(profile: String?): SettingsDefaults =
            entries.firstOrNull { it.storedProfile == profile } ?: LEGACY
    }
}
