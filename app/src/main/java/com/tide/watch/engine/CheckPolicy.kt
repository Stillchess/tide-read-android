package com.tide.watch.engine

internal enum class Reason(val message: String) {
    READY("推荐页已确认"),
    STARTING("等待小红书进入前台"),
    FOREIGN("已切出小红书"),
    LOCKED("屏幕已锁定"),
    SYSTEM("系统窗口遮挡"),
    VERIFY("请本人完成验证"),
    WAIT("等待内容列表"),
    UNKNOWN("等待识别内容列表"),
    INPUT("请退出输入页面"),
    NO_ROOT("未读取到目标窗口"),
    TOO_LARGE("页面控件过多"),
    LIMIT("已达到运行上限"),
    QUIET("夜间静默"),
    REST("已到休息时间"),
    CHANGED("执行前页面已变化"),
    REJECTED("系统拒绝手势"),
    CANCELLED("手势被取消"),
    TIMEOUT("手势回调超时"),
    PAUSED("已暂停"),
    FAILED("执行异常"),
}

internal object CheckPolicy {
    fun missingTarget(starting: Boolean): Reason = if (starting) Reason.STARTING else Reason.FOREIGN

    fun reason(
        screen: Screen,
        accepted: Boolean,
    ): Reason =
        when (screen) {
            Screen.VERIFY -> Reason.VERIFY
            Screen.SYSTEM -> Reason.SYSTEM
            Screen.UNKNOWN -> Reason.UNKNOWN
            Screen.FEED -> if (accepted) Reason.READY else Reason.UNKNOWN
            else -> Reason.WAIT
        }

    fun terminal(reason: Reason) = reason in setOf(Reason.LOCKED, Reason.SYSTEM, Reason.VERIFY, Reason.FOREIGN)

    fun gate(value: Gate) =
        when (value) {
            Gate.OPEN -> Reason.READY
            Gate.LIMIT -> Reason.LIMIT
            Gate.REST -> Reason.REST
            Gate.QUIET -> Reason.QUIET
        }

    fun scroll(
        target: Boolean,
        scrolled: Boolean,
        time: Long,
        start: Long,
    ) = target && scrolled && start > 0 && time >= start
}
