package com.tide.watch.service

internal class BrowsePlan(private val target: Int = TARGET, private val continuous: Boolean = false) {
    var completed = 0
        private set
    var needsSwipe = false
        private set
    val done get() = !continuous && completed >= target

    fun accept(result: String): Boolean {
        if (done || needsSwipe) return false
        when (result) {
            "单篇完成 · 已返回" -> completed++
            "已跳过并返回", "当前候选笔记均已看过", "未找到可确认的笔记封面" -> Unit
            else -> return false
        }
        needsSwipe = !done
        return true
    }

    fun scrolled() {
        needsSwipe = false
    }

    private companion object {
        const val TARGET = 3
    }
}
