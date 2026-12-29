package com.posecam.app.xhs

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.posecam.app.library.MyLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume

/** 桌面 Chrome UA：避免移动端被跳转 App / 登录墙 */
private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

private const val XHS_REFERER = "https://www.xiaohongshu.com/"

/**
 * 提取页面里的内容图：
 * 1) 所有 <img>（currentSrc/src/data-src）
 * 2) 页面源码里初始状态 JSON（window.__INITIAL_STATE__ 等）中的图片 URL——
 *    懒加载没滚到的图也能拿到；JSON 里常见 `https:\/\/...` 与 `\u0026` 转义，这里统一还原。
 * 支持小红书 / 抖音 / 微博 / Instagram 的图片 CDN 域名，过滤头像/图标等。
 */
private const val EXTRACT_JS = """
(function(){
  var out = [];
  var ok = /(xhscdn\.com|xiaohongshu\.com|douyinpic\.com|douyinstatic\.com|byteimg\.com|sinaimg\.cn|weibocdn\.com|cdninstagram\.com|fbcdn\.net)/i;
  var bad = /avatar|icon|logo|emoji|placeholder|default|prepost/i;
  function add(u) {
    if (!u) return;
    u = u.replace(/\\u0026/g, '&').replace(/\\u002F/gi, '/').replace(/\\\//g, '/').replace(/&amp;/g, '&');
    if (u.indexOf('data:') === 0) return;
    if (!ok.test(u)) return;
    if (bad.test(u)) return;
    out.push(u);
  }
  var imgs = document.querySelectorAll('img');
  for (var i = 0; i < imgs.length; i++) {
    var img = imgs[i];
    add(img.currentSrc || img.src || img.getAttribute('data-src') || '');
  }
  var html = document.documentElement.innerHTML;
  var re = /https?:[\\\/]+[^"'\s<>]+/g;
  var m;
  while ((m = re.exec(html)) !== null) {
    if (m[0].length <= 400) add(m[0]);
  }
  var seen = {};
  var uniq = [];
  for (var j = 0; j < out.length; j++) {
    if (!seen[out[j]]) { seen[out[j]] = 1; uniq.push(out[j]); }
  }
  return uniq;
})()
"""

/**
 * 链接导入（小红书为主，也支持抖音/微博/Instagram）：内置浏览器打开 -> 自动滚动触发懒加载 ->
 * JS 提取图片（DOM + 初始状态 JSON）-> 去重 -> 缩略图勾选 -> 下载进"我的素材"。
 */
@Composable
fun XhsImportScreen(url: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pageFinished by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }
    var foundUrls by remember { mutableStateOf<List<String>>(emptyList()) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var importing by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var importJob by remember { mutableStateOf<Job?>(null) }
    var status by remember { mutableStateOf("加载笔记中…") }

    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.userAgentString = DESKTOP_UA
            // 登录态 Cookie 持久化（登录一次后后续导入无需重复登录）
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            // 只加载远程网页：关闭本地文件/Content 访问，降低被恶意链接利用的面
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                    pageFinished = true
                    if (!loadFailed) status = "正在滚动加载图片…"
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    // 只处理主文档错误；图片/脚本等子资源失败不影响整页
                    if (request?.isForMainFrame != true) return
                    loadFailed = true
                    pageFinished = true
                    status = "页面加载失败（${error?.description ?: "网络错误"}），请检查网络后重试"
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val target = request?.url?.toString() ?: return false
                    // 拦截"打开App"等私有协议，保持在网页内
                    return target.startsWith("xhsdiscover://") ||
                        target.startsWith("weixin://")
                }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            try {
                CookieManager.getInstance().flush()
            } catch (e: Exception) {
                // ignore
            }
            webView.destroy()
        }
    }
    LaunchedEffect(url) {
        pageFinished = false
        loadFailed = false
        foundUrls = emptyList()
        webView.loadUrl(url)
    }

    // 自动滚动 + 分批提取（懒加载图片需要滚动触发）。
    // 用 suspend 的 evalJs 等每次提取回调回来再继续，状态文案不会读到旧数据。
    LaunchedEffect(pageFinished, url) {
        if (!pageFinished || loadFailed) return@LaunchedEffect
        repeat(10) {
            delay(700)
            webView.evaluateJavascript(
                "window.scrollBy(0, Math.round(window.innerHeight * 0.8));",
                null
            )
            delay(400)
            val parsed = extractImageUrls(webView.evalJs(EXTRACT_JS))
            if (parsed.isNotEmpty()) {
                val merged = XhsLink.dedupeImageUrls(foundUrls + parsed)
                if (merged.size > foundUrls.size) {
                    foundUrls = merged
                    // 默认全选：整篇笔记的图基本都要
                    selected = merged.toSet()
                }
            }
        }
        status = if (foundUrls.isEmpty()) {
            "未检测到图片：可能需要先在页面内登录，或手动浏览一下页面"
        } else {
            "检测到 ${foundUrls.size} 张图（可在页面继续滚动后重新点「重新检测」）"
        }
    }

    fun importSelected() {
        if (selected.isEmpty() || importing) return
        importing = true
        progress = 0
        val urls = selected.toList()
        importJob = scope.launch(Dispatchers.IO) {
            var ok = 0
            var firstImported: java.io.File? = null
            var cancelled = false
            try {
                for ((idx, u) in urls.withIndex()) {
                    if (!isActive) {
                        cancelled = true
                        break
                    }
                    val imported = MyLibrary.importFromUrl(context, u, DESKTOP_UA, refererFor(u))
                    if (imported != null) {
                        ok++
                        if (firstImported == null) firstImported = imported
                    }
                    withContext(Dispatchers.Main) { progress = idx + 1 }
                }
            } finally {
                val finalOk = ok
                val finalFirst = firstImported
                val wasCancelled = cancelled || !isActive
                withContext(NonCancellable + Dispatchers.Main) {
                    importing = false
                    importJob = null
                    if (finalOk > 0) {
                        XhsShareBus.latestImportedPath = finalFirst?.absolutePath
                        XhsShareBus.importedTick += 1
                    }
                    val msg = when {
                        finalOk == 0 -> "导入失败，请重试"
                        wasCancelled -> "已取消，已导入 $finalOk/${urls.size} 张"
                        else -> "已导入 $finalOk/${urls.size} 张，最新一张已设为参考图"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    if (!wasCancelled) onClose()
                }
            }
        }
    }

    BackHandler { onClose() }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
    ) {
        // 顶栏
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "从链接导入",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    status,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                enabled = !importing,
                onClick = {
                    scope.launch {
                        status = "重新检测中…"
                        val parsed = extractImageUrls(webView.evalJs(EXTRACT_JS))
                        val merged = XhsLink.dedupeImageUrls(foundUrls + parsed)
                        foundUrls = merged
                        selected = merged.toSet()
                        status = if (merged.isEmpty()) "仍未检测到图片" else "检测到 ${merged.size} 张图"
                    }
                }
            ) { Text("重新检测") }
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = "关闭", tint = Color.White)
            }
        }
        Text(
            "支持小红书 / 抖音 / 微博 / Instagram 链接；部分内容需登录后可见（登录一次会记住），页面可手动滚动",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp)
        )

        // 网页
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
            if (!pageFinished) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(36.dp)
                )
            }
        }

        // 底部选择面板
        if (foundUrls.isNotEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(vertical = 10.dp, horizontal = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (importing) "导入中 $progress/${selected.size}…" else "已选 ${selected.size}/${foundUrls.size} 张",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (importing) {
                        TextButton(onClick = { importJob?.cancel() }) {
                            Icon(Icons.Filled.Close, contentDescription = null)
                            Spacer(Modifier.size(4.dp))
                            Text("取消")
                        }
                    } else {
                        Button(
                            enabled = selected.isNotEmpty(),
                            onClick = { importSelected() }
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null)
                            Spacer(Modifier.size(4.dp))
                            Text("导入选中")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(foundUrls, key = { it }) { imageUrl ->
                        NetworkThumb(
                            url = imageUrl,
                            selected = imageUrl in selected,
                            onClick = {
                                selected = if (imageUrl in selected) {
                                    selected - imageUrl
                                } else {
                                    selected + imageUrl
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkThumb(url: String, selected: Boolean, onClick: () -> Unit) {
    val bitmap by produceState<Bitmap?>(initialValue = null, url) {
        value = withContext(Dispatchers.IO) {
            try {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 10_000
                connection.readTimeout = 15_000
                connection.setRequestProperty("User-Agent", DESKTOP_UA)
                refererFor(url)?.let { connection.setRequestProperty("Referer", it) }
                if (connection.responseCode in 200..299) {
                    val bytes = connection.inputStream.readBytes()
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                } else {
                    null
                }
            } catch (e: Exception) {
                null
            }
        }
    }
    Box(
        Modifier
            .size(86.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
    ) {
        bitmap?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (selected) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.30f))
            )
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = "已选",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            )
        }
    }
}

/** 等待 evaluateJavascript 回调，把回调式 API 包成挂起函数。 */
private suspend fun WebView.evalJs(script: String): String? = suspendCancellableCoroutine { cont ->
    evaluateJavascript(script) { result ->
        if (cont.isActive) cont.resume(result)
    }
}

/** 仅小红书 CDN 需要站内 Referer，其它平台不带以免被拒。 */
private fun refererFor(url: String): String? =
    if (XhsLink.isXiaohongshu(url)) XHS_REFERER else null

/** JS 返回的 URL 列表 -> 去重后的内容图列表（按图片路径归一化，优先高质量变体）。 */
private fun extractImageUrls(json: String?): List<String> =
    XhsLink.dedupeImageUrls(parseUrls(json))

private fun parseUrls(result: String?): List<String> {
    if (result == null || result == "null") return emptyList()
    return try {
        val array = JSONArray(result)
        (0 until array.length()).mapNotNull { i ->
            array.optString(i).takeIf { it.isNotBlank() }
        }
    } catch (e: Exception) {
        emptyList()
    }
}
