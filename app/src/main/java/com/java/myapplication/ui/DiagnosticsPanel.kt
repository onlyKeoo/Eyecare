package com.java.myapplication.ui

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.java.myapplication.notify.RestNotifier
import com.java.myapplication.notify.RestOverlayService
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal enum class DiagGroup { REMINDERS, BACKGROUND }

/** Manual 表示系统无法核验，不应计入已通过或未授权的数量。 */
internal enum class DiagStatus { Ready, NeedsAction, Manual }

/** id 与标题文案无关，供首次引导和设置自检稳定地识别同一项。 */
internal data class DiagItem(
    val id: String,
    val group: DiagGroup,
    val status: DiagStatus,
    val title: String,
    val detail: String,
    val actionLabel: String?,
    val target: Intent?,
)

@Composable
internal fun DiagRow(item: DiagItem) {
    val context = LocalContext.current
    val statusLabel = when (item.status) {
        DiagStatus.Ready -> "已就绪"
        DiagStatus.NeedsAction -> "需要设置"
        DiagStatus.Manual -> "需手动确认"
    }
    val statusColor = when (item.status) {
        DiagStatus.Ready -> MiuixTheme.colorScheme.primary
        DiagStatus.NeedsAction -> MiuixTheme.colorScheme.error
        DiagStatus.Manual -> MiuixTheme.colorScheme.onSurfaceVariantSummary
    }

    // 320dp 页面左右各留 24dp，卡片再各留 12dp，正文仍有 248dp；按钮另起一行，
    // 大字体时只增加高度，不从标题和说明里挤走宽度。
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (item.status == DiagStatus.Ready) MiuixIcons.Symbol.Ok.toImageVector() else MiuixIcons.Symbol.Info.toImageVector(),
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MiuixTheme.textStyles.title4,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Text(
                    text = statusLabel,
                    style = MiuixTheme.textStyles.footnote2,
                    color = statusColor,
                )
            }
        }
        Text(
            text = item.detail,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        if (item.actionLabel != null && item.target != null) {
            TextButton(
                text = item.actionLabel,
                onClick = { openSystemPage(context, item.target) },
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 14.dp,
                minHeight = 44.dp,
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
        }
    }
}

/** 这里只打开设置页；是否授权由系统决定，返回后的重新采集由引导入口负责。 */
private fun openSystemPage(context: Context, intent: Intent) {
    try {
        context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        try {
            context.startActivity(appDetailIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            Toast.makeText(context, "暂时无法打开系统设置，请从系统应用管理中查看", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun appDetailIntent(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        .setData(Uri.parse("package:${context.packageName}"))

/** 同一批真实查询供首次引导和设置自检复用；不记录用户点过按钮就视作授权。 */
internal fun collectDiagnostics(context: Context): List<DiagItem> {
    val pkg = context.packageName
    val list = mutableListOf<DiagItem>()

    list.add(
        checkedItem(
            id = "notification",
            group = DiagGroup.REMINDERS,
            title = "通知权限",
            readyDetail = "已允许发送通知",
            needsActionDetail = "未允许，到点提醒无法显示，请开启",
            target = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, pkg),
            query = { RestNotifier.canPostNotifications(context) },
        )
    )

    list.add(
        checkedItem(
            id = "exact",
            group = DiagGroup.REMINDERS,
            title = "精确闹钟",
            readyDetail = "已允许，可精确到点提醒",
            needsActionDetail = "系统限制，提醒可能延后几分钟",
            target = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                .setData(Uri.parse("package:$pkg")),
            query = { canScheduleExactAlarms(context) },
        )
    )

    list.add(
        checkedItem(
            id = "fullscreen",
            group = DiagGroup.REMINDERS,
            title = "全屏通知",
            readyDetail = "已允许，到点可弹出全屏休息页",
            needsActionDetail = "未允许，「到点自动全屏」只会降级为横幅通知",
            target = fullScreenIntentSettingsIntent(pkg),
            query = { canUseFullScreenIntent(context) },
        )
    )

    list.add(
        checkedItem(
            id = "overlay",
            group = DiagGroup.REMINDERS,
            title = "悬浮窗（后台全屏）",
            readyDetail = "已允许，亮屏时在别的应用里也能全屏弹出休息页",
            needsActionDetail = "未允许，在别的应用里到点无法全屏，只能横幅提醒",
            target = RestOverlayService.overlayPermissionIntent(context),
            query = { RestOverlayService.canDrawOverlay(context) },
        )
    )

    list.add(
        checkedItem(
            id = "battery",
            group = DiagGroup.BACKGROUND,
            title = "电池优化",
            readyDetail = "已排除系统电池优化，厂商后台限制仍需手动确认",
            needsActionDetail = "系统可能限制后台运行，建议设为「不限制」",
            actionLabel = "去设置",
            // 保留通用列表入口，不申请直接忽略电池优化的特殊权限。
            target = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            query = { isIgnoringBatteryOptimizations(context) },
        )
    )

    // 厂商自启动没有公开查询接口。打开过设置或返回应用都不能证明它已开启。
    list.add(
        DiagItem(
            id = "startup",
            group = DiagGroup.BACKGROUND,
            status = DiagStatus.Manual,
            title = "自启动 / 后台弹出",
            detail = "系统不提供查询接口，请手动确认：设置 → 应用管理 → 护眼时光 → 允许自启动。部分系统还需允许后台弹出。",
            actionLabel = "应用详情",
            target = appDetailIntent(context),
        )
    )

    return list
}

private fun checkedItem(
    id: String,
    group: DiagGroup,
    title: String,
    readyDetail: String,
    needsActionDetail: String,
    target: Intent?,
    actionLabel: String = "去开启",
    query: () -> Boolean,
): DiagItem {
    // 查询异常意味着未知，不应沿用旧实现把精确闹钟异常当作已授权。
    val result = try {
        query()
    } catch (_: Exception) {
        null
    }
    val status = when (result) {
        true -> DiagStatus.Ready
        false -> DiagStatus.NeedsAction
        null -> DiagStatus.Manual
    }
    return DiagItem(
        id = id,
        group = group,
        status = status,
        title = title,
        detail = when (status) {
            DiagStatus.Ready -> readyDetail
            DiagStatus.NeedsAction -> needsActionDetail
            DiagStatus.Manual -> "暂时无法读取系统状态，请打开系统设置手动确认后重新检测。"
        },
        actionLabel = when (status) {
            DiagStatus.Ready -> null
            DiagStatus.NeedsAction -> if (target != null) actionLabel else null
            DiagStatus.Manual -> if (target != null) "去确认" else null
        },
        target = if (status == DiagStatus.Ready) null else target,
    )
}

/** 低版本没有单独的精确闹钟授权；新系统的查询异常交给 checkedItem 标记为未知。 */
private fun canScheduleExactAlarms(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    return manager.canScheduleExactAlarms()
}

/** 不复用会吞掉查询异常的布尔封装，避免把「未知」展示成「未授权」。 */
private fun canUseFullScreenIntent(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    return manager.canUseFullScreenIntent()
}

private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val manager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return manager.isIgnoringBatteryOptimizations(context.packageName)
}

/** 全屏通知设置页仅在 Android 14 及以上提供。 */
private fun fullScreenIntentSettingsIntent(pkg: String): Intent? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
    return Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
        .setData(Uri.parse("package:$pkg"))
}
