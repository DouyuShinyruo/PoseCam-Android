package com.posecam.app.data

/**
 * 一张成片的元数据（按行 tsv 持久化；纯 Kotlin，可单测）。
 * 用文件名（MediaStore DISPLAY_NAME）关联相册里的成片。
 */
data class ShotRecord(
    val fileName: String,
    val createdAt: Long = 0L,
    val referenceKey: String? = null,
    val referenceTransform: String = "",
    val mode: String = "ORIGINAL",
    val composited: Boolean = false,
    /** 叠了参考图时，app 私有目录里保留的相机原图路径 */
    val rawPath: String? = null,
    val favorite: Boolean = false
) {
    fun encode(): String = listOf(
        fileName,
        createdAt.toString(),
        referenceKey.orEmpty(),
        referenceTransform,
        mode,
        if (composited) "1" else "0",
        rawPath.orEmpty(),
        if (favorite) "1" else "0"
    ).joinToString("\t") { sanitizeField(it) }

    companion object {
        fun decode(line: String): ShotRecord? {
            if (line.isBlank()) return null
            val p = line.split('\t')
            if (p.size < 8 || p[0].isBlank()) return null
            return ShotRecord(
                fileName = p[0],
                createdAt = p[1].toLongOrNull() ?: 0L,
                referenceKey = p[2].ifBlank { null },
                referenceTransform = p[3],
                mode = p[4].ifBlank { "ORIGINAL" },
                composited = p[5] == "1",
                rawPath = p[6].ifBlank { null },
                favorite = p[7] == "1"
            )
        }
    }
}

private fun sanitizeField(s: String): String =
    s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
