package com.java.myapplication.data

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import com.java.myapplication.notify.RestSoundSource
import java.io.File

/**
 * 用户设置（v2.3 扩展版）。
 *
 * 设置模型包含计时、提醒、提示音和外观。
 * 构造默认值用于全新安装；持久化数据由 [SettingsStore] 按初次使用时的默认值读取。
 */
data class AppSettings(
    // ============ 计时 ============
    val workMinutes: Int = 20,          // 用眼提醒间隔（分钟）
    val restSeconds: Int = 20,          // 休息时长（秒）
    val dailyGoalMinutes: Int = 60,     // 每日用眼目标上限（分钟）

    // ============ 提醒 ============
    /**
     * 超时二次提醒间隔（分钟，v2.4.0 新增）。
     *
     * 用眼到点后若用户一直不开始休息，每隔该分钟数重复提醒一次，直到开始休息。
     * 范围 1–30，全新安装默认 5。
     */
    val overdueRemindMinutes: Int = 5,
    val autoFullScreen: Boolean = false, // 到点是否自动弹出全屏休息页
    val dndEnabled: Boolean = false,    // 免打扰时段开关
    val dndStartMinute: Int = 12 * 60,  // 免打扰开始（当天 0 点起的分钟数，默认 12:00）
    val dndEndMinute: Int = 14 * 60,    // 免打扰结束（默认 14:00）

    // ============ 提示音（v2.3.6 新增，v2.3.8 换音源） ============
    val restEndSoundEnabled: Boolean = true, // 休息结束时是否播放提示音

    /**
     * 提示音是否同时短振动（v2.3.8 新增）。
     *
     * v2.3.8 起提示音改为「系统通知铃声 + 短振动」：
     * 通知铃声天生只有一两秒，不再需要设置时长（v2.3.7 的时长选项已移除）。
     * 新安装默认只播放声音；旧安装仍保留此前的振动设置。
     */
    val restEndSoundVibrate: Boolean = false,

    /**
     * 休息结束提示音的**音源**（v2.3.12 新增）。
     *
     * 默认「跟随系统通知铃声」—— 即用户原来听惯的那个声音。
     * v2.3.11 曾锁死为内置单音，这一版恢复为可选。
     */
    val restEndSoundSource: RestSoundSource = RestSoundSource.DEFAULT,

    /**
     * 休息结束后回到提醒发生时正在用的应用（v2.8.0）。
     *
     * 场景：在别的应用里到点只收到横幅 → 点通知进本应用休息 → 休息结束停留在这里。
     * 开启后会把那个应用拉回前台，语义是「继续刚才的事」。
     *
     * 关闭时不查询使用记录（而不是查了不跳），避免无意义地读系统数据。
     */
    val returnToAppAfterRest: Boolean = false,

    // ============ 外观 ============
    /** 主题模式（v3.4）：跟随系统 / 浅色 / 深色 */
    val themeMode: ThemeMode = ThemeMode.SYSTEM,

    val bottomBarStyle: BottomBarStyle = BottomBarStyle.DEFAULT,

    /** 玻璃效果开关与底栏款式分开，关闭效果不会改掉选中的款式。 */
    val blurBottomBar: Boolean = true,
) {
    companion object {
        /** 超时二次提醒间隔的可调范围（分钟，v2.4.0） */
        val OVERDUE_REMIND_RANGE = 1..30

        /**
         * 提示音状态的可读文案（v2.3.8，v2.3.12 增加音源）。
         *
         * 写成纯函数放在这里而不是塞进 Compose，是为了能直接单测。
         * [sourceLabel] 是当前音源名（见 [RestSoundSource.label]），关闭时不展示。
         */
        fun describeRestEndSound(
            enabled: Boolean,
            vibrate: Boolean,
            sourceLabel: String = RestSoundSource.DEFAULT.label
        ): String = when {
            !enabled -> "已关闭"
            vibrate -> "已开启（$sourceLabel + 振动）"
            else -> "已开启（$sourceLabel）"
        }

        /**
         * 休息结束是否真的短振动（v2.3.9）。
         *
         * 「同时振动」是从属于提示音的选项：提示音整个关掉时不该还震一下 ——
         * 用户关掉的是「休息结束的打扰」，不是「只关声音」。
         * 这条规则以前散在调用处，现在抽成纯函数，顺便能单测。
         */
        fun isRestEndVibrateActive(enabled: Boolean, vibrate: Boolean): Boolean =
            enabled && vibrate

        /** 把「当天 0 点起的分钟数」格式化为 HH:mm */
        fun formatMinuteOfDay(minute: Int): String {
            val m = minute.coerceIn(0, 24 * 60 - 1)
            return "%02d:%02d".format(m / 60, m % 60)
        }

        /** 解析 HH:mm，失败返回 fallback */
        fun parseMinuteOfDay(text: String, fallback: Int): Int {
            val parts = text.trim().split(":")
            if (parts.size != 2) return fallback
            val h = parts[0].toIntOrNull() ?: return fallback
            val m = parts[1].toIntOrNull() ?: return fallback
            if (h !in 0..23 || m !in 0..59) return fallback
            return h * 60 + m
        }
    }
}

enum class BottomBarStyle(val label: String, val isFloating: Boolean, internal val storageKey: String) {
    DEFAULT("默认", false, "default"),
    OS3("OS3", true, "os3"),
    OS4("OS4", true, "os4"),
    LIQUID_GLASS("液态玻璃", true, "liquid_glass"),
}

private const val KEY_BOTTOM_BAR_STYLE = "bottom_bar_style"
private const val KEY_FLOATING_BAR = "floating_bottom_bar"
private const val KEY_BLUR_BAR = "blur_bottom_bar"

/** 只有实际写入过的旧开关才说明用户用过旧底栏，不能拿隐式的 true/true 猜。 */
internal fun resolveBottomBarStyle(preferences: Map<String, *>): BottomBarStyle {
    if (KEY_BOTTOM_BAR_STYLE in preferences) {
        return BottomBarStyle.entries.firstOrNull { it.storageKey == preferences[KEY_BOTTOM_BAR_STYLE] }
            ?: BottomBarStyle.DEFAULT
    }
    val floating = preferences[KEY_FLOATING_BAR] as? Boolean
    val blur = preferences[KEY_BLUR_BAR] as? Boolean
    return when {
        floating == null && blur == null -> BottomBarStyle.DEFAULT
        floating == false -> BottomBarStyle.DEFAULT
        // 当时缺失的单个布尔设置默认为 true，悬浮加模糊用的就是 OS4 玻璃控件。
        blur == false -> BottomBarStyle.OS3
        else -> BottomBarStyle.OS4
    }
}

object SettingsStore {
    private const val PREFS = "eye_care_settings"
    private const val KEY_WORK = "work_minutes"
    private const val KEY_REST = "rest_seconds"
    /** 旧版开关，仅用于迁移：false 代表当时的「强制浅色」 */
    private const val KEY_AUTO_NIGHT = "auto_night_mode"
    private const val KEY_THEME_MODE = "theme_mode"
    // v2.3 新增
    private const val KEY_DAILY_GOAL = "daily_goal_minutes"
    private const val KEY_AUTO_FULL_SCREEN = "auto_full_screen"
    // v2.4.0
    private const val KEY_OVERDUE_REMIND_MINUTES = "overdue_remind_minutes"
    // v2.8.0
    private const val KEY_RETURN_TO_APP = "return_to_app"
    private const val KEY_DND_ENABLED = "dnd_enabled"
    private const val KEY_DND_START = "dnd_start_minute"
    private const val KEY_DND_END = "dnd_end_minute"
    // v2.3.6 新增
    private const val KEY_REST_END_SOUND = "rest_end_sound_enabled"
    // v2.3.8 新增
    // 注：v2.3.7 的 "rest_end_sound_seconds" 键已随音源改造废弃，
    // 旧设备上残留的该键会被忽略，无需清理（多条无害数据不影响行为）。
    private const val KEY_REST_END_SOUND_VIBRATE = "rest_end_sound_vibrate"
    // v2.3.12 新增：提示音音源（存 RestSoundSource 的 name；未知值回退默认）
    private const val KEY_REST_END_SOUND_SOURCE = "rest_end_sound_source"

    private const val KEY_DEFAULTS_PROFILE = "defaults_profile"
    // 引导、计时或统计可能从未保存过设置；也要识别备份恢复下来的这些旧记录。
    private val otherPrefs = listOf(
        "eye_care_onboarding", "eye_care_timer", "eye_care_stats", "eye_care_stats_v2",
        "eye_care_theme_bridge", "fg_return_cache"
    )

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 进程启动时先固定缺省值，再允许引导、诊断日志、计时等首次写入。 */
    internal fun initializeDefaults(context: Context) {
        resolveSettingsDefaults(context, prefs(context))
    }

    @Synchronized
    private fun resolveSettingsDefaults(context: Context, p: SharedPreferences): SettingsDefaults {
        if (p.contains(KEY_DEFAULTS_PROFILE)) {
            // 标记来自同一份备份或以前的会话，升级后也不能切换这批用户的默认值。
            val stored = runCatching { p.getString(KEY_DEFAULTS_PROFILE, null) }.getOrNull()
            return SettingsDefaults.fromStoredProfile(stored)
        }
        val installTimes = runCatching {
            val info = context.packageManager.getPackageInfo(
                context.packageName, PackageManager.PackageInfoFlags.of(0L)
            )
            InstallTimes(info.firstInstallTime, info.lastUpdateTime)
        }.getOrNull()
        val hasPriorWrites = runCatching {
            p.all.isNotEmpty() || otherPrefs.any {
                context.getSharedPreferences(it, Context.MODE_PRIVATE).all.isNotEmpty()
            } || File(context.filesDir, "eyecare-diagnostic.log").exists()
        }.getOrNull()
        val defaults = SettingsDefaults.forFirstUse(installTimes, hasPriorWrites)
        // 只写分流标记，不抄写任何偏好；一旦跨进程，后续产生的数据就不再参与判定。
        if (p.edit().putString(KEY_DEFAULTS_PROFILE, defaults.storedProfile).commit()) {
            return defaults
        }
        // commit 失败也可能改到内存；用旧默认覆盖，避免本次与重启后的判定不一致。
        val fallback = SettingsDefaults.LEGACY
        p.edit().putString(KEY_DEFAULTS_PROFILE, fallback.storedProfile).apply()
        return fallback
    }

    fun load(context: Context): AppSettings {
        val p = prefs(context)
        val d = resolveSettingsDefaults(context, p).settings
        val appearance = p.all
        return AppSettings(
            workMinutes = p.getInt(KEY_WORK, d.workMinutes),
            restSeconds = p.getInt(KEY_REST, d.restSeconds),
            dailyGoalMinutes = p.getInt(KEY_DAILY_GOAL, d.dailyGoalMinutes),
            overdueRemindMinutes = p.getInt(KEY_OVERDUE_REMIND_MINUTES, d.overdueRemindMinutes),
            autoFullScreen = p.getBoolean(KEY_AUTO_FULL_SCREEN, d.autoFullScreen),
            dndEnabled = p.getBoolean(KEY_DND_ENABLED, d.dndEnabled),
            dndStartMinute = p.getInt(KEY_DND_START, d.dndStartMinute),
            dndEndMinute = p.getInt(KEY_DND_END, d.dndEndMinute),
            restEndSoundEnabled = p.getBoolean(KEY_REST_END_SOUND, d.restEndSoundEnabled),
            restEndSoundVibrate = p.getBoolean(KEY_REST_END_SOUND_VIBRATE, d.restEndSoundVibrate),
            restEndSoundSource = RestSoundSource.fromKey(p.getString(KEY_REST_END_SOUND_SOURCE, null)),
            returnToAppAfterRest = p.getBoolean(KEY_RETURN_TO_APP, d.returnToAppAfterRest),
            // 迁移：老版本只有 auto_night_mode；false 等于「始终浅色」。
            // 读过一次后写入 theme_mode，之后以 theme_mode 为准。
            themeMode = p.getString(KEY_THEME_MODE, null)
                ?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
                ?: if (p.contains(KEY_AUTO_NIGHT) && !p.getBoolean(KEY_AUTO_NIGHT, true)) {
                    ThemeMode.LIGHT
                } else {
                    ThemeMode.SYSTEM
                },
            bottomBarStyle = resolveBottomBarStyle(appearance),
            blurBottomBar = appearance[KEY_BLUR_BAR] as? Boolean ?: d.blurBottomBar,
        )
    }

    fun save(context: Context, settings: AppSettings) {
        val p = prefs(context)
        resolveSettingsDefaults(context, p)
        p.edit()
            .putInt(KEY_WORK, settings.workMinutes)
            .putInt(KEY_REST, settings.restSeconds)
            .putInt(KEY_DAILY_GOAL, settings.dailyGoalMinutes)
            .putInt(KEY_OVERDUE_REMIND_MINUTES, settings.overdueRemindMinutes)
            .putBoolean(KEY_AUTO_FULL_SCREEN, settings.autoFullScreen)
            .putBoolean(KEY_DND_ENABLED, settings.dndEnabled)
            .putInt(KEY_DND_START, settings.dndStartMinute)
            .putInt(KEY_DND_END, settings.dndEndMinute)
            .putBoolean(KEY_REST_END_SOUND, settings.restEndSoundEnabled)
            .putBoolean(KEY_REST_END_SOUND_VIBRATE, settings.restEndSoundVibrate)
            .putString(KEY_REST_END_SOUND_SOURCE, settings.restEndSoundSource.name)
            .putBoolean(KEY_RETURN_TO_APP, settings.returnToAppAfterRest)
            .putString(KEY_THEME_MODE, settings.themeMode.name)
            // 兼容降级：老版本只认这个布尔值，跟着写一份，避免回退后界面错乱
            .putBoolean(KEY_AUTO_NIGHT, settings.themeMode != ThemeMode.LIGHT)
            .putString(KEY_BOTTOM_BAR_STYLE, settings.bottomBarStyle.storageKey)
            // 降级仍可用；新版加载始终以明确存下的款式为准。
            .putBoolean(KEY_FLOATING_BAR, settings.bottomBarStyle.isFloating)
            .putBoolean(KEY_BLUR_BAR, settings.blurBottomBar)
            .apply()
    }
}