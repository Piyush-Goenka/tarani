package com.cohelper.core.allowlist

import android.content.Context

/**
 * The allowlisted apps installed on this phone, other than Co-helper itself, in allowlist order.
 * This is what /understand receives as `context.installed_apps`, and how the grocery flow picks an app.
 * The manifest's `<queries>` lists every allowlisted package, so they are visible on Android 11 and later.
 */
fun installedAllowlistedApps(context: Context): List<String> {
    val pm = context.packageManager
    return Allowlist.packages.filter { it != context.packageName && pm.getLaunchIntentForPackage(it) != null }
}
