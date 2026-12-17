package com.java.myapplication.data

// 健康用眼知识卡片
data class EyeTip(
    val title: String,
    val content: String,
    val emoji: String
)

object EyeTips {
    val tips = listOf(
        EyeTip(
            emoji = "🌿",
            title = "看向远处",
            content = "连续用眼约 20 分钟后，抬头看向约 6 米外，持续至少 20 秒。"
        ),
        EyeTip(
            emoji = "💧",
            title = "完整眨眼",
            content = "看屏幕时记得自然、完整地眨几次眼，让眼睛短暂离开屏幕。"
        ),
        EyeTip(
            emoji = "💡",
            title = "调节屏幕亮度",
            content = "如果屏幕比周围环境亮得刺眼，可以调低亮度，或打开一盏柔和的灯。"
        ),
        EyeTip(
            emoji = "📏",
            title = "放大文字",
            content = "如果读字时总想凑近手机，试着调大字号，再把手机拿回舒服的位置。"
        ),
        EyeTip(
            emoji = "🍃",
            title = "远眺时选个目标",
            content = "休息时可以看窗外的楼或树梢。选一个远处的目标，暂时放下手机。"
        ),
        EyeTip(
            emoji = "🥕",
            title = "多样饮食",
            content = "日常可以搭配深色蔬菜、蛋类等食物。用眼累了，先停下来休息。"
        ),
        EyeTip(
            emoji = "☀️",
            title = "到户外走走",
            content = "条件允许时，把一次休息安排到户外，暂时离开近距离用眼的环境。"
        ),
        EyeTip(
            emoji = "🧘",
            title = "闭眼休息片刻",
            content = "不方便远眺时，可以放下手机，轻轻闭眼休息片刻。"
        ),
        EyeTip(
            emoji = "🛏️",
            title = "给睡眠留时间",
            content = "如果刷手机让你越睡越晚，可以先定一个放下手机的时间。"
        ),
        EyeTip(
            emoji = "👁️",
            title = "持续不适时就医",
            content = "如果干涩、眼痛或视物模糊持续出现，可以咨询眼科医生。"
        ),
        EyeTip(
            emoji = "🌫️",
            title = "避开直吹的风",
            content = "如果风口正对着脸，可以调整座位或风向。"
        ),
        EyeTip(
            emoji = "🎚️",
            title = "减少屏幕反光",
            content = "看见窗户或灯的倒影时，试着转动屏幕或换个位置。"
        ),
        EyeTip(
            emoji = "⏳",
            title = "读完一段就停一下",
            content = "容易忘记时间时，可以把休息安排在一段阅读或一个视频结束时。"
        ),
        EyeTip(
            emoji = "📐",
            title = "放松肩颈",
            content = "看手机时试着放松肩膀，把手机抬到舒服的位置。"
        ),
        EyeTip(
            emoji = "🚶",
            title = "离开屏幕走几步",
            content = "休息时可以把手机留在原处，起身走几步。"
        ),
        EyeTip(
            emoji = "🌙",
            title = "睡前留出无屏时间",
            content = "临睡前可以先结束正在看的内容，把手机放到伸手够不到的地方。"
        ),
        EyeTip(
            emoji = "🫧",
            title = "先停下手头的屏幕操作",
            content = "眼睛觉得不舒服时，先放下手机，给自己留一小段休息时间。"
        )
    )

    // 随机取一条（避免连续重复）
    private var lastIndex = -1
    fun random(): EyeTip {
        if (tips.isEmpty()) return EyeTip("", "", "")
        var idx = (0 until tips.size).random()
        if (tips.size > 1 && idx == lastIndex) {
            idx = (idx + 1) % tips.size
        }
        lastIndex = idx
        return tips[idx]
    }

    // 按索引取（后台提醒恢复时使用，保证与界面展示一致）
    fun byIndex(index: Int): EyeTip {
        if (index in tips.indices) return tips[index]
        return random()
    }

    // 取下一条的索引（顺序轮换，不依赖内存状态，可跨进程恢复）
    fun nextIndex(current: Int): Int {
        if (tips.isEmpty()) return -1
        return ((current + 1).coerceAtLeast(0)) % tips.size
    }
}