package com.java.myapplication.ui

import android.content.Context
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.java.myapplication.data.AppSettings
import com.java.myapplication.data.ThemeMode
import com.java.myapplication.data.EyeTips
import com.java.myapplication.data.ForegroundApp
import com.java.myapplication.data.SettingsStore
import com.java.myapplication.data.StatsStore
import com.java.myapplication.data.TimerState
import com.java.myapplication.data.TimerStore
import com.java.myapplication.timer.AlarmScheduler
import com.java.myapplication.timer.EyeTimer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// 用眼阶段：IDLE 计时中 / AWAITING 到点等待用户确认休息 / RESTING 休息倒计时中
enum class RestPhase { IDLE, AWAITING, RESTING }

/**
 * 界面状态层：只负责把 EyeTimer 的持久化状态实时呈现到 Compose。
 * 读数每次按「已落盘累计 + 本次亮屏已过去时长」重算，不承担计时职责；
 * 进程冻结/被回收期间流逝的亮屏时长在回到界面时一次性补齐。
 */
class EyeCareViewModel : ViewModel() {

    var settings by mutableStateOf(AppSettings())
        private set

    // 当前周期已累计的亮屏用眼秒数
    var elapsedSeconds by mutableIntStateOf(0)
        private set

    // 当前阶段
    var phase by mutableStateOf(RestPhase.IDLE)
        private set

    // 剩余休息秒数
    var restRemaining by mutableIntStateOf(0)
        private set

    /**
     * 休息结束后将要返回的应用名（v2.8.0）；null = 未识别到返回目标。
     *
     * 由 [syncFromStore] 从 TimerState.returnTargetPkg 解析成可显示的名字，
     * 供休息页在最后几秒提示「即将返回 <应用名>」。
     * 解析放在这里而不是 Composable 里：PackageManager 查询是 IPC，
     * 不该在每帧的组合里做。
     */
    var returnTargetLabel by mutableStateOf<String?>(null)
        private set

    /** 是否有一条「未识别到返回目标」的提示待显示（v2.8.0） */
    var returnNoticePending by mutableStateOf(false)
        private set

    /**
     * 消费掉待显示的提示。
     *
     * 在界面显示之前就把标记落盘清掉：如果等显示完再清，
     * 用户中途离开页面会导致下次进来又弹一遍。
     */
    fun consumeReturnNotice(context: Context) {
        if (!returnNoticePending) return
        returnNoticePending = false
        val s = TimerStore.load(context)
        if (s.returnNoticePending) {
            TimerStore.save(context, s.copy(returnNoticePending = false))
        }
    }

    /**
     * 取出待显示的提示文本（v2.8.5），并同步清掉持久化标记。
     *
     * 与 [consumeReturnNotice] 的区别：这个函数**只清标记、返回文本**，
     * 由调用方决定何时显示。原实现是「先清内存标记再 showSnackbar」，
     * 若 LaunchedEffect 因页面重组被取消，提示就永远不会出现 ——
     * 这正是不跳转时用户看不到任何说明的原因（实测日志里 6 次失败均无提示）。
     */
    fun takeReturnNotice(context: Context): String? {
        if (!returnNoticePending && !TimerStore.load(context).returnNoticePending) return null
        returnNoticePending = false
        val s = TimerStore.load(context)
        if (s.returnNoticePending) {
            TimerStore.save(context, s.copy(returnNoticePending = false))
        }
        return "休息已结束，未能返回原应用"
    }

    // 当前展示的健康知识
    var currentTip by mutableStateOf(EyeTips.random())
        private set

    // 今日休息次数 / 时长
    var todayCount by mutableIntStateOf(0)
        private set
    var todaySeconds by mutableIntStateOf(0)
        private set
    // 提醒开关
    var reminderEnabled by mutableStateOf(true)
        private set

    private var tickerJob: Job? = null

    // 息屏暂停提示（纯派生值，不再重复计算存储）
    val pausedByScreenOff: Boolean
        get() = reminderEnabled && phase == RestPhase.IDLE && !screenOnNow

    // 最近一次同步到的屏幕状态（供 pausedByScreenOff 使用）
    private var screenOnNow: Boolean = true

    /** 主题模式（供 MainActivity 的 Compose 主题实时读取） */
    val themeModeState: State<ThemeMode> =
        derivedStateOf { settings.themeMode }

    var inDndWindow by mutableStateOf(false)
        private set
    var showRestPrompt by mutableStateOf(false)
        private set
    var showRestCompletion by mutableStateOf(false)
        private set
    private var plannedRestEndAt = -1L

    override fun onCleared() {
        super.onCleared()
        tickerJob?.cancel()
        tickerJob = null
    }

    fun init(context: Context) {
        settings = SettingsStore.load(context)
        todayCount = StatsStore.todayRestCount(context)
        todaySeconds = StatsStore.todayRestSeconds(context)

        val state = TimerStore.load(context)
        reminderEnabled = state.reminderEnabled
        currentTip = EyeTips.byIndex(state.tipIndex)

        EyeTimer.syncScreenState(context)
        EyeTimer.resync(context, notifyMissed = true)
        syncFromStore(context)

    }

    /** 先落盘暂停再显示引导，不能用停止 UI tick 代替真实计时暂停。 */
    fun beginSetup(context: Context): Boolean {
        val started = EyeTimer.beginSetup(context)
        syncFromStore(context)
        return started
    }

    fun isSetupPending(context: Context): Boolean = EyeTimer.isSetupPending(context)

    /** completed=false 只用于已完成首次的用户关闭重看引导。 */
    fun finishSetup(context: Context, completed: Boolean = true): Boolean {
        val finished = EyeTimer.finishSetup(context, completed)
        syncFromStore(context)
        return finished
    }

    // 界面刷新循环：每秒重算读数（不承担计时职责）
    fun startTicking(context: Context) {
        if (tickerJob?.isActive == true) return
        tickerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                clockTick(context)
            }
        }
    }

    // 回到前台：自愈 + 立即刷新
    fun onForeground(context: Context) {
        EyeTimer.syncScreenState(context)
        EyeTimer.resync(context, notifyMissed = true)
        syncFromStore(context)
        startTicking(context)
    }

    // 退到后台：停掉界面刷新协程（计时交给亮/灭屏广播与系统闹钟）
    fun onBackground() {
        tickerJob?.cancel()
        tickerJob = null
    }

    // 每秒界面刷新 + 休息结束兜底自愈（避免卡在 0 秒休息页）
    fun clockTick(context: Context) {
        if (EyeTimer.isSetupPending(context) && phase != RestPhase.RESTING) {
            syncFromStore(context)
            return
        }
        // 一次 tick 只读一次盘：以前这里 load → save → load → SettingsStore.load，
        // 下面 syncFromStore 还要再读一遍同样三个 store。SharedPreferences 读是内存缓存、
        // save 是整份 apply，看着便宜，但每秒都做、且正好落在动画帧上就贵了。
        val s0 = TimerStore.load(context)

        // 跨天归零：界面每秒 tick 是「0 点整」最直接的感知点，
        // 到点即把昨天那段结算掉，让「今日用眼」从 0 重新累计。
        // 只在真的跨天时落盘 —— 以前无条件 save，等于每秒写一次 pref。
        val rolled = EyeTimer.rollOverIfDayChanged(context, s0, System.currentTimeMillis())
        val state = if (rolled != s0) {
            TimerStore.save(context, rolled)
            rolled
        } else {
            s0
        }

        if (state.phaseResting && state.restStart > 0) {
            val restSec = settings.restSeconds
            if (System.currentTimeMillis() - state.restStart >= restSec * 1000L) {
                EyeTimer.finishRest(context)
                syncFromStore(context)
                return
            }
        }
        syncFromStore(context, state)
    }

    // 从持久化状态实时计算界面读数
    private fun syncFromStore(context: Context) {
        syncFromStore(context, TimerStore.load(context))
    }

    /**
     * 同上，但由调用方传入已经读好的计时状态 —— 每秒 tick 那条路径上
     * 刚读过一次盘，没必要为了这个函数再读一遍。
     */
    private fun syncFromStore(context: Context, s: TimerState) {
        val appSettings = SettingsStore.load(context)
        val workSec = appSettings.workMinutes * 60
        val restSec = appSettings.restSeconds
        val now = System.currentTimeMillis()
        val screenOn = EyeTimer.isScreenOn(context)
        val wasQuiet = inDndWindow
        inDndWindow = DndWindow.isActiveAt(appSettings, now)
        if (inDndWindow && !wasQuiet) {
            com.java.myapplication.notify.RestNotifier.cancelReminder(context)
            com.java.myapplication.notify.RestNotifier.cancelRestEnd(context)
            com.java.myapplication.notify.RestSoundPlayer.stop()
        }
        val quietCycle = s.quietReminderCycle || (s.awaitingRest && !s.phaseResting && inDndWindow)
        if (quietCycle && !s.quietReminderCycle) {
            // 时段开始时已打开的弹窗，关闭后不能在时段结束又跳出来。
            TimerStore.save(context, s.copy(quietReminderCycle = true))
        }
        showRestPrompt = appSettings.autoFullScreen && s.awaitingRest && !s.phaseResting && !quietCycle
        if (s.phaseResting) {
            plannedRestEndAt = s.restStart + restSec * 1000L
        } else if (phase == RestPhase.RESTING) {
            showRestCompletion = !DndWindow.suppresses(appSettings, now, plannedRestEndAt)
        }

        reminderEnabled = s.reminderEnabled
        settings = appSettings
        currentTip = EyeTips.byIndex(s.tipIndex)

        // v2.8.0：只有开启「休息后返回原应用」时才解析返回目标。
        // 解析结果参与界面文案，关掉开关就不该显示「即将返回 xx」。
        val targetPkg = s.returnTargetPkg
        val quietRestEnd = s.phaseResting && DndWindow.suppresses(appSettings, now, plannedRestEndAt)
        val newLabel = if (!quietRestEnd && appSettings.returnToAppAfterRest && !targetPkg.isNullOrEmpty()) {
            ForegroundApp.appLabel(context, targetPkg)
        } else null
        if (newLabel != returnTargetLabel) returnTargetLabel = newLabel
        if (returnNoticePending != s.returnNoticePending) {
            returnNoticePending = s.returnNoticePending
        }

        val accumSec = EyeTimer.accumulatedAt(s, now, screenOn) / 1000L

        screenOnNow = screenOn

        when {
            s.phaseResting -> {
                phase = RestPhase.RESTING
                val goneSec = if (s.restStart > 0) (now - s.restStart) / 1000L else restSec.toLong()
                restRemaining = (restSec - goneSec).coerceAtLeast(0L).toInt()
                // 休息期界面也显示已累计用眼（保持在目标值附近）
                elapsedSeconds = accumSec.coerceIn(0L, workSec.toLong()).toInt()
            }
            s.awaitingRest -> {
                phase = RestPhase.AWAITING
                elapsedSeconds = workSec
                restRemaining = 0
            }
            else -> {
                phase = RestPhase.IDLE
                elapsedSeconds = accumSec.coerceIn(0L, workSec.toLong()).toInt()
                restRemaining = 0
            }
        }

        val c = StatsStore.todayRestCount(context)
        val sec = StatsStore.todayRestSeconds(context)
        if (c != todayCount || sec != todaySeconds) {
            todayCount = c
            todaySeconds = sec
        }
    }

    // 用户点通知/应用内「开始休息」：此时才开始休息倒计时
    fun startRest(context: Context) {
        EyeTimer.beginRest(context)
        syncFromStore(context)
    }

    // 稍后再说：忽略本次提醒，重新起算一个用眼周期
    fun postponeRest(context: Context) {
        EyeTimer.postponeRest(context)
        syncFromStore(context)
    }

    // 用户手动结束休息（「我已休息好」）
    fun skipRest(context: Context) {
        EyeTimer.skipRest(context)
        syncFromStore(context)
    }

    /** 休息中想多歇一会儿：给本次休息加时 [extraSeconds] 秒 */
    fun extendRest(context: Context, extraSeconds: Int) {
        EyeTimer.extendRest(context, extraSeconds)
        syncFromStore(context)
    }

    fun setReminderEnabled(context: Context, enabled: Boolean) {
        EyeTimer.setReminderEnabled(context, enabled)
        syncFromStore(context)
    }

    fun updateSettings(context: Context, newSettings: AppSettings) {
        settings = newSettings
        SettingsStore.save(context, newSettings)

        if (EyeTimer.guardSetupPause(context)) {
            syncFromStore(context)
            return
        }
        val s = TimerStore.load(context)
        if (!s.reminderEnabled) return
        val workMs = newSettings.workMinutes * 60 * 1000L
        val now = System.currentTimeMillis()

        when {
            s.phaseResting -> {
                val restEnd = s.restStart + newSettings.restSeconds * 1000L
                if (now >= restEnd) {
                    EyeTimer.finishRest(context)
                } else {
                    AlarmScheduler.scheduleRestDeadline(context, restEnd)
                }
            }
            s.awaitingRest -> AlarmScheduler.cancelWorkAlarm(context)
            else -> {
                val elapsed = EyeTimer.elapsedMs(context)
                if (elapsed >= workMs) {
                    EyeTimer.onWorkDeadline(context, notify = true)
                } else {
                    AlarmScheduler.scheduleWorkDeadline(context, now + (workMs - elapsed))
                }
            }
        }
        syncFromStore(context)
    }

    // 格式化时间 mm:ss
    fun formatTime(totalSeconds: Int): String {
        val m = totalSeconds / 60
        val s = totalSeconds % 60
        return "%02d:%02d".format(m, s)
    }

    // 进度 0f..1f
    val workProgress: Float
        get() {
            val total = settings.workMinutes * 60
            if (total <= 0) return 0f
            return (elapsedSeconds.toFloat() / total).coerceIn(0f, 1f)
        }

    /** 本轮提醒周期还剩多少秒（到点回到 0） */
    val remainingSeconds: Int
        get() {
            val total = settings.workMinutes * 60
            return (total - elapsedSeconds).coerceAtLeast(0)
        }

    /**
     * 环下方的说明文字。
     *
     * v2.7.2：这里原本是「目标 ${workMinutes} 分钟，休息 ${restSeconds} 秒」。
     * 问题在于「目标」这个词在设置页里已经专指**每日用眼目标**（默认 3 小时，
     * 用户常改成 9 小时），而环表示的其实是**本轮提醒周期**进度。
     * 同一个词指两种东西，用户看到环走了一半、下面写「目标 20 分钟」，
     * 会以为环在表示「今日额度用了 20 分钟」——实测反馈确实如此。
     *
     * 现在明确写成两条互不重叠的信息：「本轮 …」管环，「每次休息 …」管休息时长。
     * 「目标」一词不再出现在这里，它只属于设置页的「每日用眼目标」。
     */
    val cycleCaption: String
        get() = "本轮 ${settings.workMinutes}分钟 · 每次休息 ${settings.restSeconds}秒"
}