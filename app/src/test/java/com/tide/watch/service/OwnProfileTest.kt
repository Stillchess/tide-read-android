package com.tide.watch.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OwnProfileTest {
    @Test
    fun nicknameUsesProfileHeaderAndRejectsAmbiguousLabels() {
        val anchor = ProfileLabel("小红书号：id01", 120, 200, 230)
        val header =
            listOf(
                anchor,
                ProfileLabel("编辑资料", 120, 160, 194),
                ProfileLabel("id01", 120, 155, 187),
                ProfileLabel("其他作者", 500, 150, 190, true),
                ProfileLabel("个人简介", 120, 250, 280),
            )
        assertNull(ProfileName.find(header, "id01"))
        val named = header + ProfileLabel("晴天 ☀️", 124, 130, 181, true)
        assertEquals("晴天 ☀️", ProfileName.find(named, "id01"))
        assertNull(ProfileName.find(named + ProfileLabel("重叠文字", 120, 130, 181, true), "id01"))
        assertNull(ProfileName.find(named - anchor, "id01"))
    }

    @Test
    fun acceptsOnlyOwnUnambiguousId() {
        val own = listOf("编辑资料", "102 粉丝")
        assertEquals("Tide_123", OwnProfile.identify(own + "小红书号：Tide_123"))
        val parts = listOf("编辑资料按钮", "粉丝", "个人主页， 小红书号：ab_017，复制")
        assertEquals("ab_017", OwnProfile.identify(parts))
        val short = listOf("编辑", "粉丝", "小红书号：ab_017")
        assertNull(OwnProfile.identify(short))
        assertEquals("ab_017", OwnProfile.identify(short + listOf("首页", "我", "消息")))
        assertEquals("00988", OwnProfile.identify(own + listOf("小红书号", "00988")))
        assertNull(OwnProfile.identify(own + "小红书号：***"))
        assertNull(OwnProfile.identify(own + listOf("小红书号：id01", "小红书号：id02")))
        assertNull(OwnProfile.identify(listOf("关注", "粉丝", "小红书号：id01")))
        assertNull(OwnProfile.identify(listOf("编辑资料", "小红书号：id01")))
    }
}
