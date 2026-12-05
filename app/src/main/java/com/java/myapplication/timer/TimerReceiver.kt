package com.java.myapplication.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.java.myapplication.data.TimerStore

/**
 * 后台到点闹钟接收器。
 * - 工作到点 → 仅发送提醒通知，等待用户点击「开始休息」（不自动进入休息）；
 * - 休息到点 → 记录统计并衔接下一周期（若已息屏则暂停待命）；
 * 没有分支的旧版广播即使已经在途，也不会发通知或重排闹钟。
 * 进程被回收后由系统拉起本接收器执行，提醒不依赖界面存活。
 */
class TimerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        TimerTrace.event("alarm broadcast action=${intent.action}")
        when (intent.action) {
            AlarmScheduler.ACTION_WORK_DONE -> {
                // 双重确认提醒仍开启（开关切换与闹钟到期可能存在竞态）
                if (TimerStore.load(context).reminderEnabled) {
                    EyeTimer.onWorkDeadline(context)
                }
            }
            AlarmScheduler.ACTION_REST_DONE -> EyeTimer.finishRest(context)
            // 超时二次提醒（v2.4.0）：到点后用户仍未休息，每 N 分钟循环触发一次
            AlarmScheduler.ACTION_OVERDUE -> EyeTimer.onOverdueReminder(context)
        }
    }
}