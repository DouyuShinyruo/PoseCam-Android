package com.posecam.app.xhs

/** 分享文本中的媒体链接提取、图片 URL 归一化/去重（纯 Kotlin，无 Android 依赖，可单测）。 */
object XhsLink {

    // 真实分享文本是 markdown 链接格式 [url](url)，短链域名是 xhslink.cn / xhslink.com；
    // URL 字符集用白名单，避免吞进 ]、) 等符号
    private const val URL_CHARS = """[A-Za-z0-9\-._~:/?%&=;#@+]*"""

    private val URL_REGEX = Regex(
        """https?://(?:[\w.-]*(?:xiaohongshu\.com|douyin\.com|iesdouyin\.com|weibo\.com|weibo\.cn|instagram\.com|instagr\.am)/$URL_CHARS|xhslink\.(?:cn|com)/$URL_CHARS)"""
    )

    /** 从分享文本中提取第一条受支持的平台链接（保留 xsec_token 等查询参数）。 */
    fun extract(text: String): String? = URL_REGEX.find(text)?.value

    /** 是否小红书域名（用于决定下载/缩略图请求带哪个 Referer）。 */
    fun isXiaohongshu(url: String): Boolean {
        val host = hostOf(url)
        return host.endsWith("xiaohongshu.com") || host.endsWith("xhslink.cn") || host.endsWith("xhslink.com")
    }

    private fun hostOf(url: String): String =
        url.substringAfter("://", "").substringBefore('/').substringBefore('?').lowercase()

    /**
     * 图片 URL 归一化 key：
     * 去掉协议、查询串、片段与 XHS 的样式后缀（`!nd_dft_...`），host 小写。
     * 同一张图的不同尺寸/格式 CDN 变体会归到同一个 key。
     */
    fun normalizeImageKey(url: String): String {
        val noScheme = url.substringAfter("://", url)
        val noQuery = noScheme.substringBefore('?').substringBefore('#')
        val noStyle = noQuery.substringBefore('!')
        return noStyle.lowercase()
    }

    /**
     * 按 [normalizeImageKey] 去重；同一张图优先保留质量更高的变体：
     * 不含 imageView2 缩略参数、非 webp 格式优先。
     */
    fun dedupeImageUrls(urls: List<String>): List<String> {
        val best = LinkedHashMap<String, String>()
        for (u in urls) {
            val url = u.trim()
            if (url.isBlank()) continue
            val key = normalizeImageKey(url)
            val cur = best[key]
            if (cur == null || qualityScore(url) > qualityScore(cur)) best[key] = url
        }
        return best.values.toList()
    }

    private fun qualityScore(url: String): Int {
        var score = 0
        // 只看路径与查询串：CDN 主机名里也可能带 "webpic/webp" 等字样
        val pathAndQuery = url.substringAfter("://", url)
            .substringAfter('/', "")
            .lowercase()
        if (!pathAndQuery.contains("imageview2")) score += 2
        if (!pathAndQuery.contains("webp")) score += 1
        if (pathAndQuery.contains("format/jpg") || pathAndQuery.contains("format/png")) score += 1
        return score
    }
}
