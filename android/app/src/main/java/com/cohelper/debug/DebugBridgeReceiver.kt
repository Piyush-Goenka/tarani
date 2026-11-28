package com.cohelper.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.util.Log
import android.view.Display
import android.view.Surface
import com.cohelper.BuildConfig
import com.cohelper.a11y.screen.AccessibilityNodeView
import com.cohelper.a11y.service.ServiceBridge
import com.cohelper.a11y.service.displaySize
import com.cohelper.appGraph
import com.cohelper.core.ports.Clock
import com.cohelper.debug.DebugBridge.Companion.DEADLINE_MS
import com.cohelper.debug.DebugBridge.Companion.TAG

/**
 * Lets the lead dump screens and run debug actions over adb (CH-28) on phones where MIUI blocks
 * `adb shell input` and `uiautomator dump` stalls while anything animates. Debug builds only.
 *
 * The manifest exports it behind android.permission.DUMP, which the adb shell holds and no installed app
 * can get, so only adb (or the system) can send to it. Send it explicitly:
 *
 *     adb shell am broadcast -n com.cohelper.app/com.cohelper.debug.DebugBridgeReceiver \
 *         -a com.cohelper.debug.DUMP --es name uber-ride-select
 *     adb shell "am broadcast -n com.cohelper.app/com.cohelper.debug.DebugBridgeReceiver \
 *         -a com.cohelper.debug.RUN --es label 'a11y: Overlay demo'"
 *     adb shell am broadcast -n com.cohelper.app/com.cohelper.debug.DebugBridgeReceiver -a com.cohelper.debug.LIST
 *
 * Files land in /sdcard/Android/data/com.cohelper.app/files/dumps/ and each result is logged under the tag
 * CoHelperDebug. The work runs on the app scope through goAsync(); `am broadcast` prints the result line
 * as its data, or a "still running" line when the work outlives [DEADLINE_MS]. [DebugBridge] holds the logic.
 */
class DebugBridgeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (!BuildConfig.DEBUG) return
        val command = DebugBridge.parse(
            intent.action,
            intent.getStringExtra(DebugBridge.EXTRA_NAME),
            intent.getStringExtra(DebugBridge.EXTRA_LABEL),
        )
        val dir = context.getExternalFilesDir(DebugBridge.DUMPS_DIR)
        if (dir == null) {
            val line = "external storage is not available, nothing written"
            Log.w(TAG, line)
            resultData = line
            return
        }
        val graph = context.appGraph
        val bridge = DebugBridge(
            dir = dir,
            actions = graph::allDebugActions,
            serviceOn = ServiceBridge::isConnected,
            capture = { captureActiveWindow(graph.clock) },
            log = { Log.i(TAG, it) },
        )
        val pending = goAsync()
        graph.appScope.launchWithDeadline(
            deadlineMs = DEADLINE_MS,
            late = stillRunning(command, DEADLINE_MS),
            work = { bridge.execute(command) },
        ) { text ->
            pending.resultData = clipForResult(text)
            pending.finish()
        }
    }

    /** The active window through the accessibility service, or null when the service is off or no window is active. */
    private fun captureActiveWindow(clock: Clock): ScreenCapture? {
        val service = ServiceBridge.service.value ?: return null
        val root = service.rootInActiveWindow ?: return null
        val (width, height) = displaySize(service)
        return ScreenCapture(
            root = AccessibilityNodeView(root),
            pkg = root.packageName?.toString().orEmpty(),
            width = width,
            height = height,
            rotation = rotation(service),
            capturedAt = clock.nowIso(),
        )
    }

    /** The default display's rotation (Surface.ROTATION_0 to ROTATION_270, written as 0 to 3 like uiautomator). */
    private fun rotation(context: Context): Int =
        context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
}
