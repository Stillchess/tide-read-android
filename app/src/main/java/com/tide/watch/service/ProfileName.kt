package com.tide.watch.service

import kotlin.math.abs

internal data class ProfileLabel(
    val text: String,
    val left: Int,
    val top: Int,
    val bottom: Int,
    val nameField: Boolean = false,
)

internal object ProfileName {
    private val controls = setOf("我", "首页", "关注", "消息", "更多", "设置", "菜单", "分享", "编辑", "头像", "扫一扫", "返回")
    private const val MAX_LENGTH = 64
    private const val MAX_GAP = 3

    fun find(
        labels: List<ProfileLabel>,
        id: String,
    ): String? {
        val anchor = labels.firstOrNull { "小红书号" in it.text } ?: return null
        val height = (anchor.bottom - anchor.top).coerceAtLeast(1)
        val candidates =
            labels.filter {
                it.text != id && it.text !in controls && it.text.length in 1..MAX_LENGTH &&
                    !it.text.contains("小红书号") && !it.text.startsWith("编辑资料") &&
                    !it.text.contains("按钮") && !it.text.contains("IP属地") &&
                    it.bottom <= anchor.top + height / 2 && anchor.top - it.bottom <= height * MAX_GAP &&
                    abs(anchor.left - it.left) <= height * 2
            }
        val preferred = candidates.filter { it.nameField }.ifEmpty { candidates }
        val nearest = preferred.maxOfOrNull { it.bottom } ?: return null
        return preferred.filter { it.bottom == nearest }.map { it.text }.distinct().singleOrNull()
    }
}
