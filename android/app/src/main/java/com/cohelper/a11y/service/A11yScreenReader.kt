package com.cohelper.a11y.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.Point
import android.hardware.HardwareBuffer
import android.os.Build
import android.util.Base64
import android.view.Display
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.core.graphics.scale
import com.cohelper.a11y.screen.AccessibilityNodeView
import com.cohelper.a11y.screen.ScreenSerializer
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.ports.Clock
import com.cohelper.core.ports.ScreenReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * The live screen as a [ScreenSnapshot]: the active window's tree through [AccessibilityNodeView] and
 * [ScreenSerializer], with the display size from [WindowManager] and captured_at from [clock].
 *
 * - Null when the service is not connected or there is no active window.
 * - With includeScreenshot on API 30 and later, screenshot_b64 is the screen as a base64 JPEG (quality 60,
 *   scaled down to 720 px wide). Accessibility screenshots start at API 30, so below it (the team's POCO F1
 *   runs API 29) it stays null. It is also null when a capture fails: the system allows about one a second.
 * - The tree is read on [dispatcher] (IO by default), off the main thread, because each node query is a
 *   blocking call into the app on screen.
 */
class A11yScreenReader(
    private val service: () -> CoHelperAccessibilityService?,
    private val clock: Clock,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ScreenReader {

    override suspend fun snapshot(includeScreenshot: Boolean): ScreenSnapshot? = withContext(dispatcher) {
        val svc = service() ?: return@withContext null
        val snapshot = try {
            read(svc)
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            null // the service is going away mid-read: the same as no window
        } ?: return@withContext null
        if (includeScreenshot && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            snapshot.copy(screenshot_b64 = Screenshot.capture(svc))
        } else {
            snapshot
        }
    }

    private fun read(svc: AccessibilityService): ScreenSnapshot? {
        val root = svc.rootInActiveWindow ?: return null
        val (width, height) = displaySize(svc)
        return ScreenSerializer.serialize(
            AccessibilityNodeView(root), root.packageName?.toString().orEmpty(), width, height, clock.nowIso(),
        )
    }
}

/** The whole display in pixels, in the current rotation: the space node bounds and gestures use. */
internal fun displaySize(context: Context): Pair<Int, Int> {
    val windowManager = context.getSystemService(WindowManager::class.java)
    if (windowManager == null) {
        val metrics = context.resources.displayMetrics
        return metrics.widthPixels to metrics.heightPixels
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bounds = windowManager.maximumWindowMetrics.bounds
        return bounds.width() to bounds.height()
    }
    val size = Point()
    @Suppress("DEPRECATION") // The API 29 way; maximumWindowMetrics above replaces both calls from API 30.
    windowManager.defaultDisplay.getRealSize(size)
    return size.x to size.y
}

/** Accessibility screenshots, API 30 and later. */
@RequiresApi(Build.VERSION_CODES.R)
private object Screenshot {

    private const val WIDTH_PX = 720
    private const val JPEG_QUALITY = 60
    private const val TIMEOUT_MS = 3_000L

    /** Callbacks run on the system's binder thread; they only hand the result to the waiting coroutine. */
    private val direct = Executor { it.run() }

    /** The default display as a base64 JPEG, or null when the capture fails or times out. */
    suspend fun capture(service: AccessibilityService): String? {
        val shot = withTimeoutOrNull(TIMEOUT_MS) {
            suspendCancellableCoroutine<AccessibilityService.ScreenshotResult?> { cont ->
                val callback = object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                        // A result that arrives after the time-out still has its buffer freed.
                        cont.resume(screenshot) { _, late, _ -> late.hardwareBuffer.close() }
                    }

                    override fun onFailure(errorCode: Int) {
                        cont.resume(null)
                    }
                }
                try {
                    service.takeScreenshot(Display.DEFAULT_DISPLAY, direct, callback)
                } catch (e: RuntimeException) {
                    cont.resume(null) // a SecurityException when the service lacks the screenshot capability
                }
            }
        } ?: return null
        val buffer = shot.hardwareBuffer
        return try {
            encode(buffer, shot.colorSpace)
        } catch (e: RuntimeException) {
            null
        } finally {
            buffer.close()
        }
    }

    private fun encode(buffer: HardwareBuffer, colorSpace: ColorSpace): String? {
        val hardware = Bitmap.wrapHardwareBuffer(buffer, colorSpace) ?: return null
        val full = hardware.copy(Bitmap.Config.ARGB_8888, false)
        hardware.recycle()
        if (full == null) return null
        val scaled = if (full.width > WIDTH_PX) {
            val height = (full.height * WIDTH_PX.toFloat() / full.width).roundToInt().coerceAtLeast(1)
            full.scale(WIDTH_PX, height)
        } else {
            full
        }
        val jpeg = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, jpeg)
        if (scaled !== full) scaled.recycle()
        full.recycle()
        return Base64.encodeToString(jpeg.toByteArray(), Base64.NO_WRAP)
    }
}
