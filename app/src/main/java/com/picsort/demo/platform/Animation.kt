package com.picsort.demo.platform

import android.content.Context
import android.provider.Settings

fun motionDuration(context: Context, millis: Int): Int {
    val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    return if (scale == 0f) 0 else millis
}
