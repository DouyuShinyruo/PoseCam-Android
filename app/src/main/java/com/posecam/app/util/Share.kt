package com.posecam.app.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri

/** 统一的图片分享入口：除 EXTRA_STREAM 外同时设置 ClipData，兼容只读 ClipData 的接收方。 */
fun shareImage(
    context: Context,
    uri: Uri,
    title: String = "分享照片",
    mimeType: String = "image/jpeg"
) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("image", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, title))
}
