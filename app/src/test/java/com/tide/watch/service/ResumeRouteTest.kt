package com.tide.watch.service

import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class ResumeRouteTest {
    @Test
    fun identifiedCommerceOnlyReturnsFromSafeTargetWindows() {
        val goods = ResumeRoute.activity("com.xingin.commercial.goodsdetail.v2.activity.GoodsDetailActivityV2")
        val live = ResumeRoute.activity("com.xingin.alpha.audience.v2.AlphaAudienceActivityV2")
        val page = Snapshot(PageRecognizer.TARGET, setOf("1/6", "加入购物车", "立即购买"))
        assertEquals(ResumeRoute.GOODS, ResumeRoute.choose(page, Reason.UNKNOWN, true, goods))
        assertEquals(
            ResumeRoute.AUDIENCE,
            ResumeRoute.choose(page.copy(labels = setOf("直播中")), Reason.WAIT, false, live),
        )
        assertEquals(ResumeRoute.NONE, ResumeRoute.choose(page, Reason.UNKNOWN, true))
        assertEquals(ResumeRoute.NONE, ResumeRoute.activity("other.GoodsDetailActivityV2"))
        for (route in listOf(goods, live)) {
            for (label in listOf("确认订单", "支付", "安全验证", "搜索结果", "选择规格", "密码登录", "确认退出")) {
                val blocked = page.copy(labels = page.labels + label)
                assertEquals(ResumeRoute.NONE, ResumeRoute.choose(blocked, Reason.UNKNOWN, true, route))
            }
            for (reason in listOf(Reason.INPUT, Reason.VERIFY, Reason.READY, Reason.LOCKED, Reason.SYSTEM)) {
                assertEquals(ResumeRoute.NONE, ResumeRoute.choose(page, reason, true, route))
            }
            assertEquals(ResumeRoute.NONE, ResumeRoute.choose(page.copy(app = "other"), Reason.UNKNOWN, true, route))
        }
    }

    @Test
    fun updateNoticePrecedesAuthorAndCannotOverrideVerification() {
        val labels = setOf("开始关注作者的个性化更新通知", "粉丝", "关注", "获赞与收藏")
        val frame = Snapshot(PageRecognizer.TARGET, labels)
        assertEquals(ResumeRoute.NOTICE, ResumeRoute.choose(frame, Reason.UNKNOWN, true))
        assertEquals(ResumeRoute.NONE, ResumeRoute.choose(frame, Reason.VERIFY, true))
        assertEquals(ResumeRoute.NONE, ResumeRoute.choose(frame, Reason.INPUT, false))
        val feed = frame.copy(labels = setOf("个性化更新通知", "推荐页", "首页", "发现"))
        assertEquals(ResumeRoute.NONE, ResumeRoute.choose(feed, Reason.READY, false))
    }

    @Test
    fun authorThenHomeRequiresTwoDifferentActions() {
        val author = Snapshot(PageRecognizer.TARGET, setOf("获赞与收藏", "关注", "粉丝"))
        val home = Snapshot(PageRecognizer.TARGET, setOf("首页", "发现", "推荐页"))
        assertEquals(ResumeRoute.AUTHOR, ResumeRoute.choose(author, Reason.UNKNOWN, true))
        assertEquals(ResumeRoute.HOME, ResumeRoute.choose(home, Reason.WAIT, true))
        assertEquals(ResumeRoute.NONE, ResumeRoute.choose(home, Reason.READY, false))
        for (reason in listOf(Reason.INPUT, Reason.VERIFY, Reason.FOREIGN, Reason.LOCKED)) {
            assertEquals(ResumeRoute.NONE, ResumeRoute.choose(author, reason, true))
            assertEquals(ResumeRoute.NONE, ResumeRoute.choose(home, reason, true))
        }
    }
}
