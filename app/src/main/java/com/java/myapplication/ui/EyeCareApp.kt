package com.java.myapplication.ui

import android.app.Activity
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.ui.NavDisplay
import androidx.navigation3.ui.NavDisplayTransitionEffects
import com.java.myapplication.data.OnboardingStore
import com.java.myapplication.notify.RestNotifier
import com.java.myapplication.ui.design.ChromeDialog
import com.java.myapplication.ui.design.LocalGlassBackdrop
import com.java.myapplication.ui.pages.RecordsPage
import com.java.myapplication.ui.pages.RestPage
import com.java.myapplication.ui.pages.AboutPage
import com.java.myapplication.ui.pages.SettingsRoute
import com.java.myapplication.ui.pages.SettingsRouteContent
import com.java.myapplication.ui.design.RootPage
import com.java.myapplication.ui.pages.TimerPage
import com.java.myapplication.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Report
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Stopwatch
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold

internal enum class Tab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    TIMER("计时", MiuixIcons.Symbol.Stopwatch.toImageVector()),
    RECORDS("记录", MiuixIcons.Symbol.Report.toImageVector()),
    SETTINGS("设置", MiuixIcons.Symbol.Settings.toImageVector()),
    ABOUT("关于", MiuixIcons.Symbol.Info.toImageVector()),
}

/** 整个一级框架是导航栈的底层场景，详情滑入时可以盖住它的底栏。 */
@Composable
fun EyeCareApp(viewModel: EyeCareViewModel = viewModel()) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.init(context)
        RestNotifier.ensureChannel(context)
    }

    LaunchedEffect(Unit) {
        viewModel.startTicking(context)
    }

    var currentTab by rememberSaveable { mutableStateOf(Tab.TIMER) }
    var detailKey by rememberSaveable { mutableStateOf<String?>(null) }
    val openDetail: (SettingsRoute) -> Unit = { detailKey = it.key }
    val snackbarHostState = remember { SnackbarHostState() }
    var showOnboarding by rememberSaveable { mutableStateOf(viewModel.isSetupPending(context)) }
    val firstRun = !OnboardingStore.isDone(context)

    // 引导在主框架外接管整屏，避免底部导航可达；重新打开时仍回到设置 tab。
    if ((showOnboarding || viewModel.isSetupPending(context)) && viewModel.phase != RestPhase.RESTING) {
        LaunchedEffect(Unit) { viewModel.beginSetup(context) }
        fun closeGuide(completed: Boolean) {
            if (viewModel.finishSetup(context, completed)) showOnboarding = false
            else Toast.makeText(context, "保存设置状态失败，请重试", Toast.LENGTH_SHORT).show()
        }
        OnboardingScreen(
            isFirstRun = firstRun,
            onFinish = { closeGuide(true) },
            onExit = {
                if (firstRun) (context as? Activity)?.finish()
                else closeGuide(false)
            },
        )
        return
    }

    // 休息中：整页接管
    if (viewModel.phase == RestPhase.RESTING) {
        RestPage(viewModel, context)
        return
    }

    val pagerState = rememberPagerState(
        initialPage = currentTab.ordinal,
        pageCount = { Tab.entries.size },
    )
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReducedMotion()

    val goTo: (Tab) -> Unit = { tab ->
        // 先落高亮再起动画：点击是明确意图，应该立即反馈；
        // settledPage 监听继续负责手指滑动后的同步。
        currentTab = tab
        if (pagerState.currentPage != tab.ordinal) {
            scope.launch {
                if (reduceMotion) {
                    pagerState.scrollToPage(tab.ordinal)
                } else {
                    // 距离比例时长：跨 2 页不是把跨 1 页的动画播两遍，而是给更长的时长，
                    // 避免长距离"急停"。下限 2 页，让相邻切换也有过程感。
                    //
                    // 出处：算式改写自 HuaweiPods（GPL-3.0，提交 e2cf07eda485）的
                    // app/src/main/java/moe/chenxy/huaweipods/ui/MainTabsPagerState.kt；
                    // 上游用 animateScrollBy 自己算像素，这里改用 animateScrollToPage，
                    // 只保留时长算式与 EaseInOut，并补了「减少动态效果」时直接落页的分支。
                    // 修改日期：2026-11-21。详见 THIRD_PARTY_NOTICES.md。
                    val pages = kotlin.math.abs(tab.ordinal - pagerState.currentPage).coerceAtLeast(2)
                    pagerState.animateScrollToPage(
                        tab.ordinal,
                        animationSpec = tween(
                            durationMillis = 100 * pages + 100,
                            easing = androidx.compose.animation.core.EaseInOut,
                        ),
                    )
                }
            }
        }
    }

    // 主框架录制页面内容，供底栏和弹层采样；每个顶栏另取本页内容。
    // 底栏和根弹层不在录制子树内，避免玻璃采样自身。
    val navBackdrop = rememberLayerBackdrop()
    val shellSettings = viewModel.settings
    val glassBackdrop = navBackdrop.takeIf { shellSettings.blurBottomBar }
    val detail = detailKey?.let(SettingsRoute::fromKey)?.takeUnless { it == SettingsRoute.Home }
    val provider = entryProvider<SettingsRoute> {
        entry<SettingsRoute.Home> {
            MiuixScaffold(
                containerColor = MiuixTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(state = snackbarHostState) },
                bottomBar = {
                    BottomNavigation(
                        style = shellSettings.bottomBarStyle,
                        glassEnabled = shellSettings.blurBottomBar,
                        selectedTab = currentTab,
                        onSelect = goTo,
                        backdrop = glassBackdrop,
                    )
                },
            ) { innerPadding ->
                LaunchedEffect(pagerState) {
                    snapshotFlow { pagerState.settledPage }.collect { settled ->
                        currentTab = Tab.entries[settled]
                    }
                }

                // 只取顶部 inset：底部让内容一直延伸到悬浮底栏下面，
                // 这样滚动时才有内容从玻璃底下经过（模糊才有意义）。
                // 录制整块页面（柔光底 + 内容），底栏才能连背景一起模糊；
                // 只录 pager 的话，页面之外的区域在采样里是透明的，玻璃会发黑。
                // 页面底色与 HuaweiPods 一致：直接用主题 surface（深色即纯黑），
                // 不再叠自绘的绿色光斑。彩色留给控件，背景保持中性。
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (glassBackdrop != null) Modifier.layerBackdrop(glassBackdrop) else Modifier)
                        .background(MiuixTheme.colorScheme.surface)
                        .padding(
                            top = innerPadding.calculateTopPadding(),
                            // 悬浮底栏：内容延伸到底栏之下；贴底底栏：内容在栏上方结束
                            bottom = if (shellSettings.bottomBarStyle.isFloating) {
                                0.dp
                            } else {
                                innerPadding.calculateBottomPadding()
                            },
                        ),
                ) {
                    CompositionLocalProvider(LocalGlassBackdrop provides glassBackdrop) {
                        HorizontalPager(
                            state = pagerState,
                            // 三页全部预组合：否则第一次切到最后一页时，
                            // 「组合 + 首次 measure + 首次 draw」会整段砸在弹簧动画里。
                            beyondViewportPageCount = 2,
                            userScrollEnabled = detail == null,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .widthIn(max = 680.dp)
                                .fillMaxSize(),
                            key = { it },
                        ) { page ->
                            when (Tab.entries[page]) {
                                Tab.TIMER -> TimerPage(
                                    viewModel = viewModel,
                                    context = context,
                                    onOpenTimingSettings = {
                                        goTo(Tab.SETTINGS)
                                        openDetail(SettingsRoute.Timing)
                                    },
                                )
                                Tab.RECORDS -> RecordsPage(viewModel, context)
                                Tab.SETTINGS -> SettingsRouteContent(
                                    route = SettingsRoute.Home,
                                    viewModel = viewModel,
                                    context = context,
                                    snackbarHostState = snackbarHostState,
                                    onOpen = openDetail,
                                    onBack = {},
                                    onOpenSetup = {
                                        if (viewModel.beginSetup(context)) showOnboarding = true
                                        else Toast.makeText(context, "暂时无法打开引导，请结束当前休息后重试", Toast.LENGTH_SHORT).show()
                                    },
                                )
                                Tab.ABOUT -> RootPage(title = "关于") {
                                    AboutPage(
                                        context,
                                        onOpenLicense = { openDetail(SettingsRoute.References) },
                                        isActive = currentTab == Tab.ABOUT && detail == null,
                                    )
                                }
                            }
                        }
                    }
                }

                // 弹层归根 Scaffold 托管，但不能录进玻璃背景。
                if (viewModel.showRestPrompt) {
                    val haptic = LocalHapticFeedback.current
                    LaunchedEffect(Unit) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    ChromeDialog(
                        backdrop = glassBackdrop,
                        show = true,
                        title = "该让眼睛休息啦",
                        summary = "已连续用眼 ${viewModel.settings.workMinutes} 分钟。\n" +
                            "点「现在休息」后开始 ${viewModel.settings.restSeconds} 秒远眺倒计时。",
                        onDismissRequest = { viewModel.postponeRest(context) },
                    ) {
                        Button(
                            onClick = { viewModel.startRest(context) },
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 20.dp,
                            minHeight = 44.dp,
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) {
                            Text("现在休息", style = MiuixTheme.textStyles.button)
                        }
                        Box(Modifier.padding(top = 8.dp)) {
                            TextButton(
                                text = "稍后再说",
                                onClick = { viewModel.postponeRest(context) },
                                modifier = Modifier.fillMaxSize(),
                                cornerRadius = 20.dp,
                                minHeight = 44.dp,
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                            )
                        }
                    }
                }
            }
        }
        entry<SettingsRoute.Timing> { DetailPage(it, viewModel, context, glassBackdrop != null) { detailKey = null } }
        entry<SettingsRoute.Reminder> { DetailPage(it, viewModel, context, glassBackdrop != null) { detailKey = null } }
        entry<SettingsRoute.Appearance> { DetailPage(it, viewModel, context, glassBackdrop != null) { detailKey = null } }
        entry<SettingsRoute.References> { DetailPage(it, viewModel, context, glassBackdrop != null) { detailKey = null } }
        entry<SettingsRoute.Logs> { DetailPage(it, viewModel, context, glassBackdrop != null) { detailKey = null } }
    }
    val stack = if (detail == null) listOf(SettingsRoute.Home) else listOf(SettingsRoute.Home, detail)
    val entries = rememberDecoratedNavEntries(stack, entryProvider = provider)
    NavDisplay(
        entries = entries,
        transitionEffects = NavDisplayTransitionEffects(
            enableCornerClip = true,
            dimAmount = 0.5f,
            blockInputDuringTransition = true,
        ),
        onBack = { detailKey = null },
    )

    // 休息刚结束：给一条轻量回执。
    //
    // 休息页是整页替换，结束时它直接消失，用户只看到"回到了计时页"——
    // 没有任何"刚才那次休息完成了"的确认。这里补一条 Snackbar，
    // 不做闪烁、不做全屏动画（完成反馈必须克制，否则会变成干扰）。
    var previousPhase by remember { mutableStateOf(viewModel.phase) }
    LaunchedEffect(viewModel.phase) {
        val was = previousPhase
        previousPhase = viewModel.phase
        if (was == RestPhase.RESTING && viewModel.phase == RestPhase.IDLE && viewModel.showRestCompletion) {
            snackbarHostState.showSnackbar("休息完成，继续加油")
        }
    }

    // 休息结束但没能返回原应用：进入前台时补一条说明（标记持久化，不会丢）
    LaunchedEffect(viewModel.phase, viewModel.inDndWindow) {
        if (viewModel.phase == RestPhase.IDLE) {
            val msg = viewModel.takeReturnNotice(context)
            if (msg != null && !viewModel.inDndWindow) snackbarHostState.showSnackbar(msg)
        }
    }
}

@Composable
private fun DetailPage(
    route: SettingsRoute,
    viewModel: EyeCareViewModel,
    context: Context,
    glassEnabled: Boolean,
    onBack: () -> Unit,
) {
    val backdrop = rememberLayerBackdrop().takeIf { glassEnabled }
    val snackbarHost = remember { SnackbarHostState() }
    MiuixScaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(state = snackbarHost) },
    ) {
        Box(Modifier.fillMaxSize().then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)) {
            CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
                SettingsRouteContent(route, viewModel, context, snackbarHost, onOpen = {}, onBack = onBack)
            }
        }
    }
}
