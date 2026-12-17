package com.java.myapplication.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.java.myapplication.timer.TimerTrace
import com.java.myapplication.ui.design.SubPage
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import com.java.myapplication.ui.design.ChromeDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 日志独立于权限引导，排查问题时可直接从设置进入。 */
@Composable
internal fun DiagnosticLogsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    val lines = remember(context, refreshTick) { TimerTrace.lineCount(context) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    BackHandler {
        if (confirmClear) confirmClear = false else onBack()
    }

    SubPage(title = "诊断日志", onBack = onBack) {
        Spacer(Modifier.height(16.dp))
        Text(
            text = if (lines > 0) "已记录 $lines 行诊断日志" else "暂无诊断日志",
            style = MiuixTheme.textStyles.title4,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "遇到提醒异常时，可先复现问题，再分享日志协助排查。日志只保存在本机，分享时由你选择接收位置。",
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    try {
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "护眼时光诊断日志")
                            putExtra(Intent.EXTRA_TEXT, TimerTrace.exportText(context))
                        }
                        context.startActivity(Intent.createChooser(share, "分享诊断日志"))
                    } catch (_: Exception) {
                        Toast.makeText(context, "暂时无法读取或分享诊断日志，请重试", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                minHeight = 48.dp,
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text("分享诊断日志", style = MiuixTheme.textStyles.button)
            }
            TextButton(
                text = "刷新日志数量",
                onClick = { refreshTick++ },
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                minHeight = 44.dp,
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
            TextButton(
                text = "清空诊断日志",
                onClick = { confirmClear = true },
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                minHeight = 44.dp,
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "清空仅删除诊断日志，不改变计时、提醒设置或统计。已有问题记录建议先分享保存。",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }

    // 日志是复现问题的证据，清空必须再次确认，不能在入口按钮上直接删除。
    if (confirmClear) {
        ChromeDialog(
            show = true,
            title = "清空诊断日志？",
            summary = "将删除已记录的全部诊断日志，且无法恢复。\n\n" +
                "如果日志里已经包含问题复现的记录，建议先分享保存一份再清空。",
            onDismissRequest = { confirmClear = false },
        ) {
            Button(
                onClick = {
                    confirmClear = false
                    val cleared = TimerTrace.clear(context)
                    refreshTick++
                    Toast.makeText(
                        context,
                        if (cleared) "诊断日志已清空" else "清空失败，请重试",
                        Toast.LENGTH_SHORT,
                    ).show()
                },
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                minHeight = 44.dp,
                colors = ButtonDefaults.buttonColors(
                    color = MiuixTheme.colorScheme.error,
                    contentColor = MiuixTheme.colorScheme.onError,
                ),
            ) {
                Text("清空", style = MiuixTheme.textStyles.button)
            }
            Spacer(Modifier.height(8.dp))
            TextButton(
                text = "取消",
                onClick = { confirmClear = false },
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                minHeight = 44.dp,
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
        }
    }
}
