package com.posecam.app.camera

/** 拍照画幅。1:1 由 4:3 照片居中裁剪得到（CameraX 没有 1:1 的宽高比策略常量） */
enum class CaptureAspect(val label: String, val viewfinderRatio: Float, val cropsSquare: Boolean = false) {
    RATIO_3_4("3:4", 3f / 4f),
    RATIO_1_1("1:1", 1f, cropsSquare = true),
    RATIO_16_9("16:9", 9f / 16f);

    companion object {
        fun from(name: String?): CaptureAspect = values().firstOrNull { it.name == name } ?: RATIO_3_4
    }
}

enum class GridMode(val label: String) {
    OFF("关"), THIRDS("三分"), GOLDEN("黄金");

    companion object {
        fun from(name: String?): GridMode = values().firstOrNull { it.name == name } ?: OFF
    }
}

enum class RefCrop(val label: String, val targetAspect: Float?) {
    NONE("原比例", null),
    PORTRAIT_3_4("3:4", 3f / 4f),
    SQUARE("1:1", 1f),
    LANDSCAPE_4_3("4:3", 4f / 3f);

    companion object {
        fun from(name: String?): RefCrop = values().firstOrNull { it.name == name } ?: NONE
    }
}

/**
 * 参考图后处理：顺时针旋转（90° 倍数）、水平/垂直翻转、居中裁剪。
 * encode/decode 成短字符串持久化（如 "r1,fh,cportrait_3_4"），纯 Kotlin 可单测。
 */
data class RefTransform(
    val rotationQuarters: Int = 0,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val crop: RefCrop = RefCrop.NONE
) {
    fun rotatedCw(): RefTransform = copy(rotationQuarters = (rotationQuarters + 1) % 4)
    fun toggledFlipH(): RefTransform = copy(flipH = !flipH)
    fun toggledFlipV(): RefTransform = copy(flipV = !flipV)
    fun nextCrop(): RefTransform =
        copy(crop = RefCrop.values()[(crop.ordinal + 1) % RefCrop.values().size])

    fun isIdentity(): Boolean =
        rotationQuarters % 4 == 0 && !flipH && !flipV && crop == RefCrop.NONE

    fun encode(): String {
        val parts = ArrayList<String>(4)
        if (rotationQuarters % 4 != 0) parts.add("r${rotationQuarters % 4}")
        if (flipH) parts.add("fh")
        if (flipV) parts.add("fv")
        if (crop != RefCrop.NONE) parts.add("c${crop.name.lowercase()}")
        return parts.joinToString(",")
    }

    companion object {
        val IDENTITY = RefTransform()

        fun decode(code: String?): RefTransform {
            if (code.isNullOrBlank()) return IDENTITY
            var t = IDENTITY
            code.split(',').forEach { part ->
                when {
                    part.startsWith("r") -> part.removePrefix("r").toIntOrNull()?.let {
                        t = t.copy(rotationQuarters = ((it % 4) + 4) % 4)
                    }
                    part == "fh" -> t = t.copy(flipH = true)
                    part == "fv" -> t = t.copy(flipV = true)
                    part.startsWith("c") -> {
                        val name = part.removePrefix("c").uppercase()
                        RefCrop.values().firstOrNull { it.name == name }?.let { t = t.copy(crop = it) }
                    }
                }
            }
            return t
        }
    }
}

/**
 * 参考图模板：保存参考图 + 图片后处理 + 叠加层变换/模式/锁定，一键恢复。
 * 持久化为单行字符串（字段用 '|' 分隔，名称里的 '|' 保存时替换为空格）。
 */
data class RefTemplate(
    val name: String,
    val baseKey: String,
    val transformCode: String = "",
    val modeName: String = "ORIGINAL",
    val alpha: Float = 0.7f,
    val offsetXNorm: Float = 0f, // 相对取景器宽度
    val offsetYNorm: Float = 0f, // 相对取景器高度
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val locked: Boolean = false
) {
    fun encode(): String = listOf(
        name.replace('|', ' ').replace('\n', ' '),
        baseKey.replace('|', ' ').replace('\n', ' '),
        transformCode,
        modeName,
        alpha.toString(),
        offsetXNorm.toString(),
        offsetYNorm.toString(),
        scale.toString(),
        rotation.toString(),
        if (locked) "1" else "0"
    ).joinToString("|")

    companion object {
        fun decode(line: String): RefTemplate? {
            val p = line.split('|')
            if (p.size < 10 || p[0].isBlank() || p[1].isBlank()) return null
            return RefTemplate(
                name = p[0],
                baseKey = p[1],
                transformCode = p[2],
                modeName = if (p[3] == "WIREFRAME") "WIREFRAME" else "ORIGINAL",
                alpha = (p[4].toFloatOrNull() ?: 0.7f).coerceIn(0.1f, 1f),
                offsetXNorm = (p[5].toFloatOrNull() ?: 0f).coerceIn(-2f, 2f),
                offsetYNorm = (p[6].toFloatOrNull() ?: 0f).coerceIn(-2f, 2f),
                scale = (p[7].toFloatOrNull() ?: 1f).coerceIn(0.15f, 10f),
                rotation = p[8].toFloatOrNull() ?: 0f,
                locked = p[9] == "1"
            )
        }
    }
}
