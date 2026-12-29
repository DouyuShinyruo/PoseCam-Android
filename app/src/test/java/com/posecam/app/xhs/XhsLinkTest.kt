package com.posecam.app.xhs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class XhsLinkTest {

    @Test
    fun extractsMarkdownNoteLinkWithQuery() {
        val url = "https://www.xiaohongshu.com/explore/66abc?xsec_token=ABC123&xsec_source=pc_share"
        val text = "这个姿势好好看 [$url]($url) 快看看"
        assertEquals(url, XhsLink.extract(text))
    }

    @Test
    fun extractsShortLinks() {
        assertEquals(
            "https://xhslink.cn/a/abc123",
            XhsLink.extract("复制这条信息 https://xhslink.cn/a/abc123 打开小红书")
        )
        assertEquals(
            "https://xhslink.com/a/xyz",
            XhsLink.extract("https://xhslink.com/a/xyz 复制后打开")
        )
    }

    @Test
    fun doesNotSwallowMarkdownClosingParens() {
        val text = "[点击查看](https://www.xiaohongshu.com/discovery/item/123?xsec_token=tok) 复制后打开"
        assertEquals(
            "https://www.xiaohongshu.com/discovery/item/123?xsec_token=tok",
            XhsLink.extract(text)
        )
    }

    @Test
    fun ignoresNonXhsLinks() {
        assertNull(XhsLink.extract("https://example.com/post/123"))
        assertNull(XhsLink.extract(""))
        assertNull(XhsLink.extract("clipboard text only"))
    }

    @Test
    fun extractsOtherSupportedPlatforms() {
        assertEquals(
            "https://v.douyin.com/abc123/",
            XhsLink.extract("复制打开抖音 https://v.douyin.com/abc123/ 看视频")
        )
        assertEquals("https://weibo.com/123/abc", XhsLink.extract("https://weibo.com/123/abc"))
        assertEquals(
            "https://www.instagram.com/p/XYZ/?igsh=1",
            XhsLink.extract("https://www.instagram.com/p/XYZ/?igsh=1")
        )
        assertNull(XhsLink.extract("https://example.com/post/douyin"))
    }

    @Test
    fun normalizeKey_stripsSchemeQueryAndStyleSuffix() {
        assertEquals(
            "sns-webpic-qc.xhscdn.com/2024/abc/note",
            XhsLink.normalizeImageKey(
                "https://SNS-WEBPIC-QC.xhscdn.com/2024/abc/note!nd_dft_wlteh_webp_3?x=1#f"
            )
        )
    }

    @Test
    fun dedupeImageUrls_prefersHighQualityVariant() {
        val urls = listOf(
            "https://sns-webpic-qc.xhscdn.com/2024/abc/note!nd_dft_wlteh_webp_3",
            "https://sns-webpic-qc.xhscdn.com/2024/abc/note?imageView2/2/w/1080/format/webp",
            "https://sns-webpic-qc.xhscdn.com/2024/abc/note!nd_dft_wlteh_jpg_3",
            "https://sns-webpic-qc.xhscdn.com/2024/other/img!nd_dft_wlteh_webp_3"
        )
        val out = XhsLink.dedupeImageUrls(urls)
        assertEquals(2, out.size)
        assertEquals(
            "https://sns-webpic-qc.xhscdn.com/2024/abc/note!nd_dft_wlteh_jpg_3",
            out[0]
        )
    }

    @Test
    fun refererOnlyAddedForXiaohongshu() {
        org.junit.Assert.assertTrue(XhsLink.isXiaohongshu("https://www.xiaohongshu.com/explore/1"))
        org.junit.Assert.assertTrue(XhsLink.isXiaohongshu("https://xhslink.cn/a/1"))
        org.junit.Assert.assertFalse(XhsLink.isXiaohongshu("https://v.douyin.com/abc/"))
    }
}
