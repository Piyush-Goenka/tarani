package com.cohelper.a11y.exec

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.cohelper.core.allowlist.Allowlist

/** Opens an app or a URL. Both return false when the target is refused or cannot be opened. */
interface AppLauncher {
    fun openApp(pkg: String): Boolean
    fun openUrl(url: String): Boolean
}

/**
 * Starts apps with their launch intent and URLs with ACTION_VIEW, both in a new task. Anything the
 * [Allowlist] rejects is refused before an intent is built: defense in depth, since the rules engine is
 * the main guard. False too when the app is not installed or nothing handles the URL.
 *
 * [context] is read on each call. Pass the connected accessibility service when there is one: an app
 * whose accessibility service is bound may start activities from the background (Android 10 and later).
 */
class AndroidAppLauncher(private val context: () -> Context) : AppLauncher {

    override fun openApp(pkg: String): Boolean {
        if (!Allowlist.packageAllowed(pkg)) return false
        val ctx = context()
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return start(ctx, intent)
    }

    override fun openUrl(url: String): Boolean {
        if (!Allowlist.urlAllowed(url)) return false
        return start(context(), Intent(Intent.ACTION_VIEW, url.toUri()))
    }

    private fun start(ctx: Context, intent: Intent): Boolean = try {
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }
}
