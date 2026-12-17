package com.java.myapplication.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.java.myapplication.R
import com.java.myapplication.data.Disclaimer
import com.java.myapplication.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 首次启动与设置入口共用。版式、固定底部操作区与 Pager 默认弹簧参考
 * HyperIsland（MIT，bbd81b670b2f）的 OnboardingPage；内容与状态为本项目实现。
 * 禁止手势跨页，避免绕过知悉确认；未授权的提醒功能只说明影响，不阻断使用。
 */
@Composable
internal fun OnboardingScreen(
    isFirstRun: Boolean,
    onFinish: () -> Unit,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val pager = rememberPagerState(pageCount = { 5 })
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReducedMotion()
    var accepted by rememberSaveable { mutableStateOf(false) }
    var items by remember(context) { mutableStateOf(collectDiagnostics(context)) }
    var confirmContinue by remember { mutableStateOf(false) }

    // 系统权限页往返不销毁引导；旋转/重建由 Pager 与 rememberSaveable 恢复步骤和勾选。
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) items = collectDiagnostics(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun goTo(page: Int) {
        if (pager.isScrollInProgress) return
        scope.launch {
            if (reduceMotion) pager.scrollToPage(page.coerceIn(0, 4))
            else pager.animateScrollToPage(page.coerceIn(0, 4))
        }
    }

    BackHandler {
        if (confirmContinue) confirmContinue = false
        else if (!pager.isScrollInProgress) {
            if (pager.currentPage == 0) onExit() else goTo(pager.currentPage - 1)
        }
    }

    val permissions = items.filter { it.group == DiagGroup.REMINDERS }
    val background = items.filter { it.group == DiagGroup.BACKGROUND }
    val remaining = permissions.count { it.status != DiagStatus.Ready }

    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { _ ->
        Column(
            Modifier.fillMaxSize()
                .background(MiuixTheme.colorScheme.surface)
                .statusBarsPadding().navigationBarsPadding(),
        ) {
            Row(
                Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (pager.currentPage != 0) {
                    Text("护眼时光", style = MiuixTheme.textStyles.title4)
                }
                Spacer(Modifier.weight(1f))
                if (!isFirstRun) {
                    IconButton(onClick = onExit) {
                        Icon(MiuixIcons.Symbol.Close1.toImageVector(), contentDescription = "关闭引导")
                    }
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                // 320dp 手机：左右各24，按钮各130dp；宽屏限制内容宽度，不把卡片拉满。
                val contentWidth = if (maxWidth >= 600.dp) minOf(maxWidth * .60f, 600.dp) else maxWidth
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    HorizontalPager(
                        state = pager,
                        userScrollEnabled = false,
                        beyondViewportPageCount = 0,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    ) { page ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            GuideStep(
                                modifier = Modifier.width(contentWidth),
                                centered = page == 0 || page == 4,
                            ) {
                                when (page) {
                                    0 -> {
                                        // painterResource 不支持自适应启动图标 XML，使用同源位图前景。
                                        Box(Modifier.size(116.dp).clip(RoundedCornerShape(28.dp)).background(Color.White)) {
                                            Image(
                                                painterResource(R.mipmap.ic_launcher_fg),
                                                contentDescription = null,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }
                                        Spacer(Modifier.height(28.dp))
                                        Text("护眼时光", fontSize = 40.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                        Spacer(Modifier.height(12.dp))
                                        GuideSummary("每 20 分钟，望向 6 米外的远方 20 秒。")
                                        Spacer(Modifier.height(24.dp))
                                        GuideSummary("引导期间暂停提醒计时，设置完成后继续。")
                                    }
                                    1 -> {
                                        GuideHeading(MiuixIcons.Symbol.Info.toImageVector(), "开始之前", "请阅读以下说明")
                                        GuideCard {
                                            Text(Disclaimer.TEXT, style = MiuixTheme.textStyles.body2)
                                        }
                                        Spacer(Modifier.height(12.dp))
                                        Row(
                                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                                .clickable(role = Role.Checkbox) { accepted = !accepted }
                                                .padding(horizontal = 8.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Checkbox(
                                                state = if (accepted) ToggleableState.On else ToggleableState.Off,
                                                onClick = { accepted = !accepted },
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Text("我已阅读并知悉以上说明", modifier = Modifier.weight(1f), style = MiuixTheme.textStyles.body1)
                                        }
                                    }
                                    2 -> {
                                        GuideHeading(MiuixIcons.Symbol.Settings.toImageVector(), "让提醒准时到达", "按需开启权限，返回这里后会自动更新状态")
                                        permissions.forEach { item -> DiagRow(item); Spacer(Modifier.height(10.dp)) }
                                        GuideSummary(if (remaining == 0) "提醒权限已就绪" else "还有 $remaining 项未就绪，可稍后再设置。")
                                        TextButton("重新检测", onClick = { items = collectDiagnostics(context) })
                                    }
                                    3 -> {
                                        GuideHeading(MiuixIcons.Symbol.Settings.toImageVector(), "保持后台运行", "以下设置有助于减少系统省电策略对提醒的影响")
                                        background.forEach { item -> DiagRow(item); Spacer(Modifier.height(10.dp)) }
                                        GuideSummary("自启动由各手机系统管理，应用无法自动核验；确认后可继续。")
                                        TextButton("重新检测", onClick = { items = collectDiagnostics(context) })
                                    }
                                    4 -> {
                                        Icon(MiuixIcons.Symbol.Ok.toImageVector(), contentDescription = null, tint = MiuixTheme.colorScheme.primary, modifier = Modifier.size(80.dp))
                                        Spacer(Modifier.height(24.dp))
                                        Text("准备好了", style = MiuixTheme.textStyles.title1, textAlign = TextAlign.Center)
                                        Spacer(Modifier.height(12.dp))
                                        GuideSummary(if (remaining == 0) "完成后返回应用，按原有提醒设置继续计时。" else "有 $remaining 项提醒权限尚未就绪或需手动确认，相关提醒方式可能受限。你可以随时从设置重新进入引导。")
                                        Spacer(Modifier.height(12.dp))
                                        GuideSummary("自启动仍需在系统设置中手动确认。")
                                    }
                                }
                            }
                        }
                    }
                    Row(
                        Modifier.width(contentWidth).padding(horizontal = 24.dp, vertical = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(
                            onClick = { goTo(pager.currentPage - 1) },
                            enabled = pager.currentPage > 0 && !pager.isScrollInProgress,
                            modifier = Modifier.weight(1f), minHeight = 48.dp,
                        ) { Text("上一步") }
                        Button(
                            onClick = {
                                when (pager.currentPage) {
                                    2 -> {
                                        val latest = collectDiagnostics(context)
                                        items = latest
                                        if (latest.any { it.group == DiagGroup.REMINDERS && it.status != DiagStatus.Ready }) confirmContinue = true
                                        else goTo(3)
                                    }
                                    4 -> onFinish()
                                    else -> goTo(pager.currentPage + 1)
                                }
                            },
                            enabled = !pager.isScrollInProgress && (pager.currentPage != 1 || accepted),
                            modifier = Modifier.weight(1f), minHeight = 48.dp,
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) { Text(if (pager.currentPage == 4) "完成" else "下一步") }
                    }
                }
            }
        }
        if (confirmContinue) {
            OverlayDialog(
                show = true,
                title = "部分提醒设置尚未就绪",
                summary = "${permissions.filter { it.status != DiagStatus.Ready }.joinToString("、") { it.title }}尚未就绪。你可以稍后设置，相关提醒方式可能受限。",
                onDismissRequest = { confirmContinue = false },
            ) {
                Button(
                    onClick = { confirmContinue = false; goTo(3) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) { Text("仍要继续") }
                TextButton("继续设置", onClick = { confirmContinue = false }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun GuideStep(modifier: Modifier, centered: Boolean, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        // 滚动容器会以无限高度测量子项；补上视口最小高度才有真正的垂直居中，
        // 横屏或大字体超高时仍可滚动，底部翻页按钮留在视口外层。
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight).padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (centered) Arrangement.Center else Arrangement.Top,
            content = content,
        )
    }
}

@Composable
private fun GuideHeading(icon: ImageVector, title: String, summary: String) {
    Icon(icon, contentDescription = null, tint = MiuixTheme.colorScheme.primary, modifier = Modifier.size(70.dp))
    Spacer(Modifier.height(18.dp))
    Text(title, style = MiuixTheme.textStyles.title1, textAlign = TextAlign.Center)
    Spacer(Modifier.height(8.dp))
    GuideSummary(summary)
    Spacer(Modifier.height(22.dp))
}

@Composable
private fun GuideSummary(text: String) {
    Text(text, style = MiuixTheme.textStyles.body1, color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 460.dp))
}

@Composable
private fun GuideCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(MiuixTheme.colorScheme.surfaceContainer).padding(18.dp), content = content)
}
