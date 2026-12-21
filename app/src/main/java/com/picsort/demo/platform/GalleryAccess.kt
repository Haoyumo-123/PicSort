package com.picsort.demo.platform

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

data class GalleryAccess(val photos: Boolean, val videos: Boolean, val selected: Boolean) {
    val granted get() = photos || videos || selected
    val partial get() = selected && (!photos || !videos)
}

fun galleryPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    )
    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

fun galleryAccess(context: Context): GalleryAccess {
    fun has(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    if (Build.VERSION.SDK_INT < 33) {
        val storage = has(Manifest.permission.READ_EXTERNAL_STORAGE)
        return GalleryAccess(storage, storage, false)
    }
    return GalleryAccess(
        has(Manifest.permission.READ_MEDIA_IMAGES), has(Manifest.permission.READ_MEDIA_VIDEO),
        Build.VERSION.SDK_INT >= 34 && has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED),
    )
}
