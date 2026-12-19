package com.kalemleciz.service

import android.accessibilityservice.AccessibilityService
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.Executor

/**
 * Accessibility service:
 * - permission-free screen capture via takeScreenshot()
 * - foreground app tracking via TYPE_WINDOW_STATE_CHANGED (app filter)
 */
class StudyAccessibilityService : AccessibilityService() {

    var controller: OverlayController? = null
        private set

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        controller = OverlayController(this)
        Log.d(TAG, "service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            event.packageName?.toString()?.let { pkg ->
                controller?.onForegroundPackageChanged(pkg)
            }
        }
    }

    override fun onInterrupt() {}

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        controller?.onConfigurationChanged()
    }

    /**
     * Captures the screen. The result comes back as a hardware bitmap;
     * it is converted to a software copy and the source buffer is closed
     * immediately. Nothing is written to disk at any stage.
     */
    fun captureScreen(callback: (bitmap: Bitmap?, error: Int?) -> Unit) {
        val executor = Executor { command -> command.run() }
        takeScreenshot(Display.DEFAULT_DISPLAY, executor, object : TakeScreenshotCallback {
            override fun onSuccess(screenshot: ScreenshotResult) {
                try {
                    val buffer = screenshot.hardwareBuffer
                    val colorSpace = screenshot.colorSpace
                    val hwBitmap = Bitmap.wrapHardwareBuffer(buffer, colorSpace)
                    buffer.close() // hardware buffer closed immediately

                    if (hwBitmap == null) {
                        callback(null, null)
                        return
                    }
                    // software copy — hardware bitmaps cannot be cropped/compressed
                    val software = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                    hwBitmap.recycle()
                    if (software == null) {
                        callback(null, null)
                        return
                    }
                    callback(software, null)
                } catch (t: Throwable) {
                    Log.w(TAG, "screen copy error: ${t.message}")
                    callback(null, null)
                }
            }

            override fun onFailure(errorCode: Int) {
                Log.d(TAG, "takeScreenshot error code: $errorCode")
                callback(null, errorCode)
            }
        })
    }

    override fun onDestroy() {
        controller?.destroy()
        controller = null
        if (instance == this) instance = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "KalemleCiz"
        var instance: StudyAccessibilityService? = null
            private set

        fun isRunning(): Boolean = instance != null
    }
}
