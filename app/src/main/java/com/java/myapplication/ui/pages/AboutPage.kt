package com.java.myapplication.ui.pages

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.java.myapplication.R
import com.java.myapplication.data.AppInfo
import com.java.myapplication.ui.DisclaimerDialog
import com.java.myapplication.ui.design.HyperDivider
import com.java.myapplication.ui.design.HyperSection
import com.java.myapplication.ui.design.HyperSpace
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 关于页（v3.1 重做，参考 HyperIsland 的 AboutPage 结构）。
 *
 * ## 版式
 *
 * 上一版是「一张卡里塞版本号 + 仓库地址 + 两个按钮」。参考项目给出的是
 * **居中头图 → 分组列表** 的结构：头图承担品牌与版本，下面全是可点的行。
 * 这比在卡里摆两个按钮更像系统设置页，也更好扫读。
 *
 */
@Composable
fun AboutPage(context: Context, onOpenLicense: () -> Unit) {
    val versionName = remember(context) { AppInfo.versionName(context) }
    var showDisclaimer by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(HyperSpace.Tight))
        AboutHero(versionName = versionName)
        Spacer(Modifier.height(HyperSpace.Section))

        HyperSection(title = "项目") {
            ArrowPreference(
                title = "打开仓库",
                summary = AppInfo.REPO_URL_SHORT,
                onClick = { openUrl(context, AppInfo.REPO_URL) },
            )
            HyperDivider(startInset = 16.dp)
            ArrowPreference(
                title = "免责声明",
                summary = "使用前请阅读",
                onClick = { showDisclaimer = true },
            )
        }

        Spacer(Modifier.height(HyperSpace.Section))

        HyperSection(title = "版本") {
            BasicComponent(
                title = "当前版本",
                summary = "v$versionName",
            )
            HyperDivider(startInset = 16.dp)
            // 许可证与第三方声明：APK 里带着全文，这里给入口
            ArrowPreference(
                title = "参考与致谢",
                summary = "开源组件、设计参考与许可证全文",
                onClick = onOpenLicense,
            )
        }
    }

    if (showDisclaimer) {
        DisclaimerDialog(onDismiss = { showDisclaimer = false })
    }
}

/** 关于页品牌图案与桌面共用前景资源，避免两处图标不一致。 */
@Composable
private fun AboutHero(versionName: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Card(
            modifier = Modifier.size(88.dp),
            colors = CardDefaults.defaultColors(color = Color.White),
        ) {
            Image(
                painter = painterResource(R.mipmap.ic_launcher_fg),
                contentDescription = null,
                modifier = Modifier.size(88.dp),
            )
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = "护眼时光",
            style = MiuixTheme.textStyles.title2.copy(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
            color = MiuixTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "v$versionName",
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
