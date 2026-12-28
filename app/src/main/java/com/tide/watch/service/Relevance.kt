package com.tide.watch.service

import com.tide.watch.domain.InteractionRules
import java.text.Normalizer

// Build the vocabulary once for this task. It never changes the user's search rotation.
internal class Relevance(track: String, rules: InteractionRules) {
    private val denied = (ads + rules.excluded).map(::normalize).filter(String::isNotBlank)
    private val terms =
        buildSet {
            val seeds = (rules.terms + track).map(::normalize).filter { it.isNotBlank() && !blocked(it) }
            addAll(seeds)
            seeds.map { it.replace(suffix, "") }.filter { it.length >= 2 && !blocked(it) }.forEach { add(it) }
            for (group in topics) {
                if (seeds.any { seed -> group.any { word -> word in seed } }) addAll(group)
            }
        }

    private fun blocked(text: String) = denied.any { it in text }

    fun match(
        cover: Set<String>,
        detail: Set<String>,
    ): MatchSource {
        val cards = cover.map(::normalize)
        val body = detail.map(::normalize)
        return when {
            cards.any(::blocked) || body.any(::blocked) -> MatchSource.EXCLUDED
            cards.any { text -> terms.any { it in text } } -> MatchSource.COVER
            body.any { text -> terms.any { it in text } } -> MatchSource.DETAIL
            else -> MatchSource.NONE
        }
    }

    private companion object {
        val suffix = Regex("(?:入门教程|新手入门|教程|技巧|攻略|指南|心得|分享)$")
        val spaces = Regex("\\s+")

        fun normalize(value: String) = Normalizer.normalize(value, Normalizer.Form.NFKC).lowercase().replace(spaces, "")

        val ads = listOf("广告", "赞助", "推广", "带货", "商业合作", "立即购买", "商品链接")

        // Expand from explicit seeds only. A related term must not activate another topic.
        val topics =
            listOf(
                "家居 装修 家装 新家 入住新房 乔迁 硬装 软装 全屋 户型 玄关 客厅 卧室 衣柜 厨房 收纳 梦想中的家",
                "收纳 整理术 衣柜整理 空间利用 断舍离 储物柜 收纳盒",
                "美食 食谱 菜谱 下饭菜 家常菜 烘焙 探店 做饭",
                "美妆 化妆 底妆 眼影 唇妆 粉底 妆容 护肤",
                "数码 手机 平板电脑 耳机 相机 显卡 笔记本电脑",
                "母婴 宝宝 辅食 新生儿 育儿 孕期 待产",
                "摄影 拍照技巧 摄像 构图 人像摄影 镜头 焦距 光圈",
                "旅行 旅游 旅拍 自由行 出游 旅游攻略",
                "健身 减脂 增肌 力量训练 有氧运动 健身房",
                "宠物 萌宠 养猫 养狗 猫咪 狗狗 铲屎官",
                "穿搭 服饰 服装搭配 显瘦搭配 通勤装",
                "咖啡 拿铁 美式咖啡 意式浓缩 手冲咖啡 咖啡豆",
                "露营 露营地 帐篷 天幕 野营 营地",
            ).map { it.split(' ') }
    }
}

internal val MatchSource.label: String get() =
    when (this) {
        MatchSource.COVER -> "封面相关"
        MatchSource.DETAIL -> "详情相关"
        MatchSource.EXCLUDED -> "已排除"
        MatchSource.NONE -> "未命中"
    }
