package com.example.vision

import android.content.Context

/**
 * Play-Protect Safe Edition: Background screen recording service is removed.
 * Screen & photo vision uses Android's zero-permission Photo Picker and Live CameraX frames.
 */
object BondhuScreenShareService {
    @Suppress("UNUSED_PARAMETER")
    fun stop(context: Context) {
        LiveVisionHub.setScreenShareActive(false)
    }
}
