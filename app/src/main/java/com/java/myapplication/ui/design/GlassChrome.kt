package com.java.myapplication.ui.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.overlay.OverlayDialog

/** 仅包含主框架的页面，不包含底栏、弹层或它们的遮罩。 */
internal val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

@Composable
internal fun ChromeDialog(
    show: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    summary: String? = null,
    backdrop: Backdrop? = LocalGlassBackdrop.current,
    content: @Composable () -> Unit,
) {
    if (backdrop != null) {
        GlassDialog(
            show = show,
            backdrop = backdrop,
            title = title,
            summary = summary,
            onDismissRequest = onDismissRequest,
            content = content,
        )
    } else {
        OverlayDialog(
            show = show,
            title = title,
            summary = summary,
            onDismissRequest = onDismissRequest,
            content = content,
        )
    }
}

@Composable
internal fun ChromeBottomSheet(
    show: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    val backdrop = LocalGlassBackdrop.current
    if (backdrop != null) {
        // 固定标题下不需要额外的头部间距；滚轮沿用原来的测量和确认行为。
        GlassBottomSheet(show = show, backdrop = backdrop, title = title, onDismissRequest = onDismissRequest) {
            content()
        }
    } else {
        OverlayBottomSheet(show = show, title = title, onDismissRequest = onDismissRequest, content = content)
    }
}
