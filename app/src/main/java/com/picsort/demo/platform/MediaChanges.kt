package com.picsort.demo.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat

class MediaChanges(private val context: Context, private val onChange: () -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private val reload = Runnable(onChange)
    private var watching = false
    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = schedule()
    }
    private val volumes = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = schedule()
    }

    fun start() {
        if (watching) return
        watching = true
        val resolver = context.contentResolver
        resolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
        resolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addDataScheme("file")
        }
        ContextCompat.registerReceiver(context, volumes, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    fun stop() {
        if (!watching) return
        watching = false
        handler.removeCallbacks(reload)
        context.contentResolver.unregisterContentObserver(observer)
        context.unregisterReceiver(volumes)
    }

    private fun schedule() {
        handler.removeCallbacks(reload)
        handler.postDelayed(reload, 260)
    }
}
