package com.java.myapplication.ui.design

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.dp

/**
 * 版式的取值表（v3.0 整体重做）。
 *
 * ## 为什么要有这个文件
 *
 * 上一版把 34sp 标题、26dp 圆角、24dp 页边距直接写在每个页面里，结果是
 * 「设置页 24dp、计时页 24dp、二级页 20dp」这种到处差 4dp 的状态 ——
 * 单看每页都还行，连起来翻页时左右基准线会轻微跳动。
 *
 * 这次改成：**页面结构只允许从这张表取值**。数值不多，但每一项都对应
 * 界面里的一个层级，改一处就整页一致。
 *
 * ## 为什么只有三档间距
 *
 * 间距的职责是表达「谁和谁是一伙的」。档位一多，就变成凭手感微调，
 * 最后没有任何两处相同。这里只保留：
 * - [Row]：同一张卡片里两行的间距；
 * - [Section]：两张卡片之间（一个分组结束）；
 * - [Page]：页面左右留白，也是所有卡片的左右基准线。
 */
object HyperSpace {
    /**
     * 页面左右留白；所有卡片、标题、按钮都对齐这条线。
     *
     * v3.2：16 → 14。参考项目是 12dp，但我们的行里有长句说明，
     * 12dp 会让换行更碎；14dp 是"更紧凑但不挤"的折中。
     */
    val Page = 14.dp

    /** 分组之间（两张卡片之间） */
    val Section = 22.dp

    /** 卡片内一行的上下内距 */
    val Row = 13.dp

    /** 紧凑间隔：标题与其说明、数值与其单位 */
    val Tight = 5.dp

    /** 一级页底部留白：内容要能从悬浮底栏底下滚过，因此留一条栏高 */
    val BottomWithNav = 112.dp
}

/** 保持高频进度更新与按压使用各自的节奏。 */
object HyperMotion {
    /** 按压反馈：快进快出，不能有惯性 */
    val Press = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessHigh,
    )

    /** 进度条推进：略慢于交互，避免每秒都在"跳" */
    val Progress = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessLow,
    )
}
