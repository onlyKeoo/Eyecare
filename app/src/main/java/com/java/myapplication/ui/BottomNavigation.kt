package com.java.myapplication.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.java.myapplication.data.BottomBarStyle
import com.java.myapplication.ui.design.HyperMotion
import com.java.myapplication.ui.theme.rememberReducedMotion
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarDisplayMode
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.glass
import top.yukonga.miuix.kmp.material.GlassBackground
import top.yukonga.miuix.kmp.material.GlassBlur
import top.yukonga.miuix.kmp.material.GlassColorBlendMode
import top.yukonga.miuix.kmp.material.GlassColorLayer
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassMaterial
import top.yukonga.miuix.kmp.material.GlassRefract
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun BottomNavigation(
    style: BottomBarStyle,
    glassEnabled: Boolean,
    selectedTab: Tab,
    onSelect: (Tab) -> Unit,
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
) {
    val sampled = if (glassEnabled && LocalView.current.isHardwareAccelerated) backdrop else null
    val barModifier = if (style.isFloating) modifier.zIndex(2f) else modifier
    when (style) {
        BottomBarStyle.DEFAULT -> NavigationBar(
            modifier = barModifier,
            color = MiuixTheme.colorScheme.surface,
            showDivider = true,
            mode = NavigationBarDisplayMode.IconAndText,
        ) {
            Tab.entries.forEach { tab ->
                NavigationBarItem(
                    selected = tab == selectedTab,
                    onClick = { onSelect(tab) },
                    icon = tab.icon,
                    label = tab.label,
                )
            }
        }
        BottomBarStyle.OS3 -> Os3Navigation(selectedTab, onSelect, sampled, barModifier)
        BottomBarStyle.OS4 -> {
            val items = remember { Tab.entries.map { GlassNavigationItem(it.icon, it.label, it.label) } }
            // rc06 本身在无采样时改用不透明主题底色，保留 OS4 的布局和交互。
            GlassNavigationBar(
                items = items,
                selectedIndex = selectedTab.ordinal,
                onSelect = { onSelect(Tab.entries[it]) },
                backdrop = sampled,
                modifier = barModifier.fillMaxWidth().padding(horizontal = 30.dp),
            )
        }
        BottomBarStyle.LIQUID_GLASS -> LiquidNavigation(selectedTab, onSelect, sampled, barModifier)
    }
}

@Composable
private fun Os3Navigation(
    selectedTab: Tab,
    onSelect: (Tab) -> Unit,
    backdrop: LayerBackdrop?,
    modifier: Modifier,
) {
    val surface = MiuixTheme.colorScheme.surfaceContainer
    val shape = CircleShape
    val tint = surface.copy(alpha = 0.76f)
    val frostedSurface = if (backdrop == null) {
        Modifier.background(surface, shape)
    } else {
        // OS3 只磨砂，不扭曲背景；色层压低滚动内容的对比度，让图标保持可读。
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = { blur(22.dp.toPx()) },
            onDrawSurface = { drawRect(tint) },
        )
    }
    FloatingSlot(modifier) {
        // 胶囊限宽 248dp，扣除内边距后四项各有约 55dp，宽于 48dp 触控下限。
        Row(
            modifier = Modifier.widthIn(max = 248.dp).fillMaxWidth()
                .shadow(3.dp, shape).clip(shape)
                .then(frostedSurface)
                .padding(horizontal = 14.dp, vertical = 2.dp)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { tab ->
                FloatingNavigationBarItem(
                    selected = tab == selectedTab,
                    onClick = { onSelect(tab) },
                    icon = tab.icon,
                    label = tab.label,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun LiquidNavigation(
    selectedTab: Tab,
    onSelect: (Tab) -> Unit,
    backdrop: LayerBackdrop?,
    modifier: Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val surface = colors.surfaceContainer
    val dark = surface.luminance() < 0.5f
    val reduceMotion = rememberReducedMotion()
    val shape = remember { GlassShape(cornerRadius = 28.dp, smoothing = 0.55f) }
    val optics = remember(dark) {
        // 磨砂会抹掉折射用的轮廓。缩小模糊范围，让扭曲集中在镜面边缘。
        val base = GlassDefaults.style(dark)
        base.copy(
            edge = base.edge.copy(width = 25f, thickness = 92f),
            refract = GlassRefract(ior = 2.25f),
            blur = GlassBlur(small = 6f, big = 26f),
            background = GlassBackground(saturation = 0.05f, brightness = 0f, burn = 0f, unShade = 0f),
        )
    }
    val lensSurface = if (backdrop == null) {
        Modifier.background(surface, shape)
    } else {
        val material = remember(surface, dark) {
            GlassMaterial(
                blurRadius = 5.dp,
                first = GlassColorLayer(surface.copy(alpha = if (dark) 0.74f else 0.58f), GlassColorBlendMode.SrcOver),
            )
        }
        Modifier.glass(backdrop = backdrop, shape = shape, style = optics, material = material)
    }
    FloatingSlot(modifier) {
        // 320dp 宽扣除两侧留白，四项各约 70dp；标签不会挤占点击区域。
        Row(
            modifier = Modifier.widthIn(max = 342.dp).fillMaxWidth()
                .shadow(4.dp, shape).clip(shape)
                .then(lensSurface)
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { tab ->
                val selected = tab == selectedTab
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val scale by animateFloatAsState(
                    targetValue = if (pressed && !reduceMotion) 0.92f else 1f,
                    animationSpec = HyperMotion.Press,
                    label = "LiquidTabPress",
                )
                val tint = if (selected) colors.primary else colors.onSurface
                // 按压只缩放里面的高亮和图标，手指下的点击区域不跟着缩小。
                Box(
                    modifier = Modifier.weight(1f)
                        .heightIn(min = 52.dp)
                        .selectable(selected, interaction, indication = null, role = Role.Tab) { onSelect(tab) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 2.dp)
                            .fillMaxWidth()
                            .graphicsLayer { scaleX = scale; scaleY = scale }
                            .background(
                                if (selected || pressed) colors.primary.copy(alpha = if (pressed) 0.22f else 0.12f)
                                else Color.Transparent,
                                CircleShape,
                            )
                            .padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Icon(tab.icon, contentDescription = null, modifier = Modifier.size(23.dp), tint = tint)
                        Text(tab.label, color = tint, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingSlot(modifier: Modifier, content: @Composable () -> Unit) {
    val safeArea = WindowInsets.navigationBars.union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    Box(
        modifier = modifier.fillMaxWidth()
            .windowInsetsPadding(safeArea)
            .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}
