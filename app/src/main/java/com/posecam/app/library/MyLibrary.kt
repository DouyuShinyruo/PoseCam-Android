package com.posecam.app.library

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** 用户的专属素材库：导入的参考图保存在应用私有目录。 */
object MyLibrary {

    private val extensions = setOf("jpg", "jpeg", "png", "webp")
    private const val MAX_PACK_ENTRY_BYTES = 25L * 1024 * 1024

    fun dir(context: Context): File =
        File(context.filesDir, "library").apply { mkdirs() }

    fun list(context: Context): List<File> =
        dir(context).listFiles { f -> f.extension.lowercase() in extensions }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    /** 把相册选中的图片复制进素材库，返回新文件。 */
    fun import(context: Context, uri: Uri): File? {
        return try {
            // 批量导入可能在同一毫秒内完成，加随机后缀避免重名覆盖
            val target = File(
                dir(context),
                "ref_${System.currentTimeMillis()}_${(100..999).random()}.jpg"
            )
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (target.length() > 0) {
                target
            } else {
                target.delete()
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    fun delete(file: File) {
        file.delete()
    }

    /** 从网络 URL 下载图片进素材库（带 UA/Referer 降低 403 概率）。 */
    fun importFromUrl(
        context: Context,
        url: String,
        userAgent: String? = null,
        referer: String? = null
    ): File? {
        var connection: HttpURLConnection? = null
        return try {
            connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.instanceFollowRedirects = true
            userAgent?.let { connection.setRequestProperty("User-Agent", it) }
            referer?.let { connection.setRequestProperty("Referer", it) }
            if (connection.responseCode !in 200..299) {
                return null
            }
            val contentType = connection.contentType ?: ""
            // 登录墙/风控页会把 HTML 以 200 返回，别把网页当图片存进素材库
            if (contentType.contains("text/html", ignoreCase = true)) {
                return null
            }
            val ext = when {
                contentType.contains("png", ignoreCase = true) -> "png"
                contentType.contains("webp", ignoreCase = true) -> "webp"
                else -> "jpg"
            }
            val target = File(
                dir(context),
                "ref_xhs_${System.currentTimeMillis()}_${(100..999).random()}.$ext"
            )
            connection.inputStream.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            if (target.length() > 0) {
                target
            } else {
                target.delete()
                null
            }
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * 把素材库打包成 zip 导出：API 29+ 写到系统「下载/PoseCam」，旧系统写到应用外部目录。
     * @return 成功时返回可展示的位置描述
     */
    fun exportPack(context: Context): String? {
        val files = list(context)
        if (files.isEmpty()) return null
        val name = "posecam_library_${System.currentTimeMillis()}.zip"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                    put(MediaStore.Downloads.RELATIVE_PATH, "Download/PoseCam")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                try {
                    resolver.openOutputStream(uri)?.use { os -> writePack(files, os) }
                        ?: throw IllegalStateException("无法写入")
                    val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                    resolver.update(uri, done, null, null)
                    "下载/PoseCam/$name"
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    null
                }
            } else {
                val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "exports")
                    .apply { mkdirs() }
                val file = File(dir, name)
                FileOutputStream(file).use { os -> writePack(files, os) }
                file.absolutePath
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun writePack(files: List<File>, os: java.io.OutputStream) {
        ZipOutputStream(BufferedOutputStream(os)).use { zip ->
            files.forEach { f ->
                zip.putNextEntry(ZipEntry(f.name))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /**
     * 从 zip 素材包导入图片：只收图片扩展名、只取文件名（防路径穿越）、单文件上限 25MB。
     * @return 成功导入的数量
     */
    fun importPack(context: Context, uri: Uri): Int {
        var count = 0
        val destDir = dir(context)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(BufferedInputStream(input)).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val name = File(entry.name).name
                            val ext = name.substringAfterLast('.', "").lowercase()
                            if (ext in extensions) {
                                val target = File(
                                    destDir,
                                    "pack_${System.currentTimeMillis()}_${(100..999).random()}.$ext"
                                )
                                var written = 0L
                                target.outputStream().use { out ->
                                    val buf = ByteArray(16 * 1024)
                                    while (true) {
                                        val n = zip.read(buf)
                                        if (n <= 0) break
                                        written += n
                                        if (written > MAX_PACK_ENTRY_BYTES) break
                                        out.write(buf, 0, n)
                                    }
                                }
                                if (written in 1L..MAX_PACK_ENTRY_BYTES) {
                                    count++
                                } else {
                                    target.delete()
                                }
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }
        } catch (e: Exception) {
            // 返回已成功导入的数量
        }
        return count
    }
}
