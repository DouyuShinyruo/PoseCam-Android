package com.posecam.app.data

import android.content.Context
import android.content.SharedPreferences

class AppSettings(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("posecam_settings", Context.MODE_PRIVATE)

    var defaultAlpha: Float
        get() = sp.getFloat(KEY_ALPHA, 0.7f)
        set(value) = sp.edit().putFloat(KEY_ALPHA, value).apply()

    var compositeOnCapture: Boolean
        get() = sp.getBoolean(KEY_COMPOSITE, true)
        set(value) = sp.edit().putBoolean(KEY_COMPOSITE, value).apply()

    /** 上次使用的参考图："res:insp_street_walk" 或 "file:/path/to.jpg" */
    var lastReference: String?
        get() = sp.getString(KEY_LAST_REF, null)
        set(value) = sp.edit().putString(KEY_LAST_REF, value).apply()

    /** 上次参考图的后处理（翻转/旋转/裁剪），RefTransform.encode() 格式 */
    var lastReferenceTransform: String
        get() = sp.getString(KEY_LAST_REF_TRANSFORM, "") ?: ""
        set(value) = sp.edit().putString(KEY_LAST_REF_TRANSFORM, value).apply()

    var guideShown: Boolean
        get() = sp.getBoolean(KEY_GUIDE, false)
        set(value) = sp.edit().putBoolean(KEY_GUIDE, value).apply()

    /** 收藏的素材文件路径集合 */
    var favorites: Set<String>
        get() = sp.getStringSet(KEY_FAVORITES, emptySet()) ?: emptySet()
        set(value) = sp.edit().putStringSet(KEY_FAVORITES, value).apply()

    /** 最近使用的参考图 key（file:/res:，最多5张，新→旧） */
    var recentRefs: List<String>
        get() = sp.getString(KEY_RECENT, null)
            ?.split('\n')
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        set(value) = sp.edit().putString(KEY_RECENT, value.joinToString("\n")).apply()

    /** 参考图模板列表（RefTemplate.encode()，一行一条） */
    var referenceTemplates: List<String>
        get() = sp.getString(KEY_TEMPLATES, null)
            ?.split('\n')
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        set(value) = sp.edit().putString(KEY_TEMPLATES, value.joinToString("\n")).apply()

    var gridMode: String
        get() = sp.getString(KEY_GRID, "OFF") ?: "OFF"
        set(value) = sp.edit().putString(KEY_GRID, value).apply()

    var levelOn: Boolean
        get() = sp.getBoolean(KEY_LEVEL, false)
        set(value) = sp.edit().putBoolean(KEY_LEVEL, value).apply()

    var mirrorFront: Boolean
        get() = sp.getBoolean(KEY_MIRROR_FRONT, true)
        set(value) = sp.edit().putBoolean(KEY_MIRROR_FRONT, value).apply()

    var captureAspect: String
        get() = sp.getString(KEY_ASPECT, "RATIO_3_4") ?: "RATIO_3_4"
        set(value) = sp.edit().putString(KEY_ASPECT, value).apply()

    var watermarkOn: Boolean
        get() = sp.getBoolean(KEY_WATERMARK, false)
        set(value) = sp.edit().putBoolean(KEY_WATERMARK, value).apply()

    var highQualityComposite: Boolean
        get() = sp.getBoolean(KEY_HIGH_QUALITY, false)
        set(value) = sp.edit().putBoolean(KEY_HIGH_QUALITY, value).apply()

    private companion object {
        const val KEY_ALPHA = "default_alpha"
        const val KEY_COMPOSITE = "composite_on_capture"
        const val KEY_LAST_REF = "last_reference"
        const val KEY_LAST_REF_TRANSFORM = "last_reference_transform"
        const val KEY_GUIDE = "guide_shown"
        const val KEY_FAVORITES = "favorites"
        const val KEY_RECENT = "recent_refs"
        const val KEY_TEMPLATES = "reference_templates"
        const val KEY_GRID = "grid_mode"
        const val KEY_LEVEL = "level_on"
        const val KEY_MIRROR_FRONT = "mirror_front"
        const val KEY_ASPECT = "capture_aspect"
        const val KEY_WATERMARK = "watermark_on"
        const val KEY_HIGH_QUALITY = "high_quality_composite"
    }
}
