package com.jeremy.desktop

import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.view.Display
import android.view.Surface
import java.io.OutputStream

class VirtualDisplayStreamer(
    private val context: Context,
    private val width: Int,
    private val height: Int,
    private val densityDpi: Int
) {
    private var virtualDisplay: VirtualDisplay? = null
    private var outputStream: OutputStream? = null

    val displayId: Int
        get() = virtualDisplay?.display?.displayId ?: Display.INVALID_DISPLAY

    fun start(stream: OutputStream, surface: Surface? = null) {
        stop()
        outputStream = stream
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
        virtualDisplay = displayManager?.createVirtualDisplay(
            "ShizukuDesktopDisplay",
            width,
            height,
            densityDpi,
            surface,
            flags
        )
    }

    fun stop() {
        virtualDisplay?.release()
        virtualDisplay = null
        outputStream = null
    }
}
