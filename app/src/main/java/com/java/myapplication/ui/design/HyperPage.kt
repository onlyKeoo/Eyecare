package com.java.myapplication.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun RootPage(
    title: String,
    subtitle: String = "",
    actions: @Composable RowScope.() -> Unit = {},
    glassHeaderContent: @Composable (Backdrop) -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    ChromePage(title = title, subtitle = subtitle, actions = actions, glassHeaderContent = glassHeaderContent, content = content)
}

@Composable
fun SubPage(
    title: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    ChromePage(title = title, onBack = onBack, content = content)
}

@Composable
private fun ChromePage(
    title: String,
    subtitle: String = "",
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    glassHeaderContent: @Composable (Backdrop) -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val behavior = if (onBack == null) MiuixScrollBehavior() else null
    val scroll = rememberScrollState()
    val surface = MiuixTheme.colorScheme.surface
    val scrollModifier = if (behavior == null) Modifier else Modifier.nestedScroll(behavior.nestedScrollConnection)
    if (LocalGlassBackdrop.current != null) {
        val backdrop = rememberLayerBackdrop()
        // 顶栏与录制本页内容的层是兄弟节点，既不采样自身，也不依赖外层 Pager 的位移。
        // 每个二级场景仍有完整、不透明的底板，避免导航转场透出上一页。
        Scaffold(
            containerColor = surface,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                GlassTopAppBar(
                    title = title,
                    subtitle = subtitle,
                    expandable = onBack == null,
                    scrollBehavior = behavior,
                    backdrop = backdrop,
                    progressiveBlur = true,
                    isContentScrolled = scroll.canScrollBackward,
                    navigationIcon = {
                        if (onBack != null) GlassIconButton(onClick = onBack) { BackIcon() }
                    },
                    actions = actions,
                    bottomContent = { glassHeaderContent(backdrop) },
                )
            },
        ) { padding ->
            Column(
                Modifier.fillMaxSize().layerBackdrop(backdrop).background(surface)
                    .then(scrollModifier).verticalScroll(scroll).padding(horizontal = HyperSpace.Page),
            ) {
                Spacer(Modifier.height(padding.calculateTopPadding()))
                content()
                PageEndSpacing(isDetail = onBack != null)
            }
        }
    } else {
        Column(Modifier.fillMaxSize().background(surface)) {
            if (onBack == null) {
                TopAppBar(title = title, largeTitle = title, subtitle = subtitle, scrollBehavior = behavior, actions = actions)
            } else {
                SmallTopAppBar(title = title, color = Color.Transparent, navigationIcon = {
                    IconButton(onClick = onBack) { BackIcon() }
                })
            }
            Column(
                Modifier.weight(1f).then(scrollModifier).verticalScroll(scroll).padding(horizontal = HyperSpace.Page),
            ) {
                content()
                PageEndSpacing(isDetail = onBack != null)
            }
        }
    }
}

@Composable
private fun PageEndSpacing(isDetail: Boolean) {
    if (isDetail) {
        Spacer(Modifier.navigationBarsPadding().height(HyperSpace.Section))
    } else {
        Spacer(Modifier.height(HyperSpace.BottomWithNav))
    }
}

@Composable
private fun BackIcon() {
    Icon(
        imageVector = MiuixIcons.Symbol.Back.toImageVector(),
        contentDescription = "返回",
        tint = MiuixTheme.colorScheme.onBackground,
    )
}
