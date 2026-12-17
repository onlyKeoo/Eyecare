package com.java.myapplication.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.java.myapplication.data.AppInfo
import com.java.myapplication.data.Disclaimer
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import com.java.myapplication.ui.design.ChromeDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 关于页的只读说明与全屏引导共享同一份文案。 */
@Composable
fun DisclaimerDialog(onDismiss: () -> Unit) {
    ChromeDialog(show = true, title = "免责声明", onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Text(Disclaimer.TEXT, style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            Spacer(Modifier.height(12.dp))
            Text("项目仓库：${AppInfo.REPO_URL}", style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantActions)
        }
        Spacer(Modifier.height(14.dp))
        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp,
            minHeight = 44.dp, colors = ButtonDefaults.buttonColorsPrimary()) {
            Text("知道了", style = MiuixTheme.textStyles.button)
        }
    }
}
