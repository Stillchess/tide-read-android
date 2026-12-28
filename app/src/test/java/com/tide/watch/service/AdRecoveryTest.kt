package com.tide.watch.service

import com.tide.watch.engine.PageRecognizer
import com.tide.watch.engine.Reason
import com.tide.watch.engine.Screen
import com.tide.watch.engine.Snapshot
import org.junit.Assert.*
import org.junit.Test

class AdRecoveryTest {
    private val ad = Snapshot(PageRecognizer.TARGET, setOf("广告", "返回", "评论"))

    @Test
    fun missingBackRequiresUnambiguousCommentText() {
        val text = "这条评论提到了广告"
        val snap = Snapshot(PageRecognizer.TARGET, setOf("说点什么", "回复", text))
        val fields = listOf("app:id/comment_content" to text)
        assertEquals(AdEvidence.UNCERTAIN, AdRecovery.classify(snap, true))
        val quoted = AdRecovery.commentMention(snap, fields)
        assertTrue(quoted)
        assertEquals(AdEvidence.MENTION, AdRecovery.classify(snap, true, quoted))
        assertEquals(AdEvidence.BLOCKED, AdRecovery.classify(snap, false, quoted))
        assertFalse(AdRecovery.commentMention(snap, fields + ("ad_banner" to text)))
        assertFalse(AdRecovery.commentMention(snap.copy(labels = snap.labels + "广告"), fields))
        assertEquals(AdEvidence.PROMOTION, AdRecovery.classify(snap.copy(labels = snap.labels + "立即购买"), true, quoted))
    }

    @Test
    fun bodyMentionDoesNotTurnDetailIntoPromotion() {
        val note =
            Snapshot(
                PageRecognizer.TARGET,
                setOf("返回", "图文详情", "说点什么", "品牌赞助提升曝光，作者讨论如何购买与验证"),
            )
        assertEquals(AdEvidence.MENTION, AdRecovery.classify(note, true))
        assertTrue(LikePolicy.safe(note.labels))
    }

    @Test
    fun singleImageAdWithoutAlbumIndexOnlyReturnsFromKnownNote() {
        assertTrue(AdRecovery.canSkip(ad, Reason.WAIT, 1809, 1812, 1812))
        assertFalse(AdRecovery.canSkip(ad, Reason.WAIT, 1809, 1809, 1809))
        assertFalse(AdRecovery.canSkip(ad, Reason.WAIT, 1809, 1812, 1813))
        assertFalse(AdRecovery.canSkip(ad, Reason.WAIT, -1, 1812, 1812))
        assertFalse(AdRecovery.canSkip(ad.copy(app = "other"), Reason.WAIT, 1809, 1812, 1812))
        assertFalse(AdRecovery.canSkip(ad.copy(labels = setOf("广告")), Reason.WAIT, 1809, 1812, 1812))
    }

    @Test
    fun mentionRequiresIndependentDetailEvidence() {
        val note = ad.copy(labels = setOf("返回", "第1张，共3张", "评论说这不是广告"))
        assertEquals(AdEvidence.MENTION, AdRecovery.classify(note, true))
        assertEquals(AdEvidence.BLOCKED, AdRecovery.classify(note, false))
        assertEquals(AdEvidence.PROMOTION, AdRecovery.classify(note.copy(labels = note.labels + "赞助"), true))
        assertNotEquals(Screen.AD, PageRecognizer.recognize(AdRecovery.withoutHint(note)).screen)
        assertEquals(AdEvidence.UNCERTAIN, AdRecovery.classify(note.copy(labels = setOf("返回", "提到广告")), true))
    }

    @Test
    fun guardsAlwaysTakePriority() {
        for (label in listOf("安全验证", "登录", "确认支付", "权限请求", "搜索结果", "取消", "用户主页", "开屏广告")) {
            val page = ad.copy(labels = ad.labels + label)
            assertFalse(label, AdRecovery.canSkip(page, Reason.WAIT, 1809, 1812, 1812))
        }
        for (reason in listOf(
            Reason.READY,
            Reason.INPUT,
            Reason.LOCKED,
            Reason.VERIFY,
            Reason.SYSTEM,
            Reason.NO_ROOT,
        )) {
            assertFalse(AdRecovery.canSkip(ad, reason, 1809, 1812, 1812))
        }
    }

    @Test
    fun failedCoverMemoryIsBoundedAndTaskScoped() {
        val failed = FailedCovers()
        failed.remember("cover:123")
        assertTrue("cover:123" in failed)
        assertFalse("cover:123" in FailedCovers())
        repeat(32) { failed.remember("other$it") }
        assertFalse("cover:123" in failed)
        assertTrue("other31" in failed)
    }
}
