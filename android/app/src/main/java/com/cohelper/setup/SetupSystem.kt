package com.cohelper.setup

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.cohelper.core.ports.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume

/**
 * The Android side of setup: reading the live permission status, opening the right Settings screen
 * for each fix (with fallbacks, since OEM Settings differ), the OEM autostart screen, the Geocoder and
 * the share sheet. minSdk is 29, so every newer API sits behind a Build.VERSION.SDK_INT check.
 */
object SetupSystem {

    /** The six checklist flags as the phone reports them now. [serviceReady] is A11yModule.serviceReady. */
    fun liveStatus(context: Context, serviceReady: () -> Boolean, settings: AppSettings): PermissionStatus =
        PermissionStatus(
            mic = hasPermission(context, Manifest.permission.RECORD_AUDIO),
            notifications = notificationsAllowed(context),
            accessibility = try {
                serviceReady()
            } catch (e: RuntimeException) {
                false
            },
            exactAlarm = exactAlarmsAllowed(context),
            batteryUnrestricted = ignoresBatteryOptimizations(context),
            paired = settings.deviceToken != null,
        )

    fun hasPermission(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Below API 33 there is no runtime permission: notifications are on unless switched off in App info. */
    fun notificationsAllowed(context: Context): Boolean {
        val enabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            enabled && hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            enabled
        }
    }

    /** Exact alarms need a permission only from API 31; on Android 10 and 11 they are always allowed. */
    fun exactAlarmsAllowed(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() ?: false
        } else {
            true
        }

    fun ignoresBatteryOptimizations(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) ?: false

    /**
     * True when Co-helper is switched on under Accessibility, whether or not the service is running.
     * Switched on but not connected usually means the OEM battery saver stopped it.
     */
    fun accessibilityEnabledInSettings(context: Context): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val prefix = context.packageName + "/"
        return enabled.split(':').any { it.trim().startsWith(prefix, ignoreCase = true) }
    }

    // ---- Opening Settings screens ----------------------------------------------------------------

    /** Starts the first intent that opens. False when none of them could be opened. */
    fun open(context: Context, vararg intents: Intent): Boolean {
        for (intent in intents) {
            if (context.findActivity() == null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
                return true
            } catch (e: ActivityNotFoundException) {
                // Try the next one: OEM builds drop or rename some Settings screens.
            } catch (e: SecurityException) {
                // Same: some OEM screens are not exported to other apps.
            }
        }
        return false
    }

    private fun packageUri(context: Context): Uri = "package:${context.packageName}".toUri()

    fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(context))

    /** App info, where MIUI also keeps Autostart, Battery saver and Other permissions. */
    fun openAppDetails(context: Context): Boolean =
        open(context, appDetailsIntent(context), Intent(Settings.ACTION_SETTINGS))

    fun openAccessibilitySettings(context: Context): Boolean =
        open(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), appDetailsIntent(context))

    /** The app's notification switches: the fix below API 33, or when the permission is granted but notifications are off. */
    fun openNotificationSettings(context: Context): Boolean = open(
        context,
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        appDetailsIntent(context),
    )

    /**
     * A checklist fix that is a Settings action (not "runtime:" and not "setup:pair"), falling back to the
     * battery optimisation list and then App info.
     */
    @SuppressLint("BatteryLife") // Sideloaded on the family's own phones, never a Play Store build.
    fun openSettingsFix(context: Context, action: String): Boolean {
        val intents = buildList {
            when (action) {
                PermissionChecklist.FIX_EXACT_ALARM ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(Intent(action, packageUri(context)))
                PermissionChecklist.FIX_BATTERY -> {
                    add(Intent(action, packageUri(context)))
                    add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
                else -> add(Intent(action))
            }
            add(appDetailsIntent(context))
        }
        return open(context, *intents.toTypedArray())
    }

    /** Which family of battery saver this phone has, from the maker, else the brand. */
    fun oem(): OemAutostart.Oem =
        OemAutostart.oemOf(Build.MANUFACTURER.orEmpty()).takeIf { it != OemAutostart.Oem.OTHER }
            ?: OemAutostart.oemOf(Build.BRAND.orEmpty())

    fun autostartComponents(): List<Pair<String, String>> =
        OemAutostart.components(Build.MANUFACTURER.orEmpty()).ifEmpty { OemAutostart.components(Build.BRAND.orEmpty()) }

    /** The OEM autostart screen, else App info (the card's fallback for every other maker). */
    fun openAutostart(context: Context): Boolean {
        val oemScreens = autostartComponents().map { (pkg, cls) -> Intent().setComponent(ComponentName(pkg, cls)) }
        return open(context, *(oemScreens + appDetailsIntent(context)).toTypedArray())
    }

    // ---- Pairing and places ----------------------------------------------------------------------

    /** "Xiaomi POCOPHONE F1": the maker, then the model unless the model already starts with it. */
    fun deviceName(): String {
        val maker = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val name = if (maker.isEmpty() || model.startsWith(maker, ignoreCase = true)) model else "$maker $model"
        return name.trim().ifEmpty { PairingService.DEFAULT_DEVICE_NAME }
    }

    fun share(context: Context, text: String): Boolean {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        return open(context, Intent.createChooser(send, "Share with family"))
    }

    /** Opens the point in Google Maps (or the browser), so the child can check it before saving. */
    fun openMap(context: Context, lat: Double, lng: Double): Boolean =
        open(context, Intent(Intent.ACTION_VIEW, "https://www.google.com/maps/search/?api=1&query=$lat,$lng".toUri()))

    /** A Geocoder hit: the point, and the address line it matched (for the child to confirm). */
    data class Found(val lat: Double, val lng: Double, val addressLine: String?)

    fun geocoderAvailable(): Boolean = Geocoder.isPresent()

    /** The first match for [query], looked for inside India first; null when nothing matches or Geocoder fails. */
    suspend fun geocode(context: Context, query: String): Found? {
        if (query.isBlank() || !Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.forLanguageTag("en-IN"))
        val hit = lookup(geocoder, query, insideIndia = true) ?: lookup(geocoder, query, insideIndia = false)
        return hit?.let { Found(it.latitude, it.longitude, it.getAddressLine(0)) }
    }

    // India's bounding box, so "Hanuman Mandir, Connaught Place" does not match a temple abroad.
    private const val SOUTH = 6.5
    private const val WEST = 68.0
    private const val NORTH = 35.7
    private const val EAST = 97.5

    private suspend fun lookup(geocoder: Geocoder, query: String, insideIndia: Boolean): Address? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                val listener = object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (cont.isActive) cont.resume(addresses.firstOrNull())
                    }

                    override fun onError(errorMessage: String?) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
                try {
                    if (insideIndia) {
                        geocoder.getFromLocationName(query, 1, SOUTH, WEST, NORTH, EAST, listener)
                    } else {
                        geocoder.getFromLocationName(query, 1, listener)
                    }
                } catch (e: IllegalArgumentException) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        } else {
            withContext(Dispatchers.IO) {
                try {
                    @Suppress("DEPRECATION") // The listener form is API 33+; this blocking form is the only one on Android 10.
                    val found = if (insideIndia) {
                        geocoder.getFromLocationName(query, 1, SOUTH, WEST, NORTH, EAST)
                    } else {
                        geocoder.getFromLocationName(query, 1)
                    }
                    found?.firstOrNull()
                } catch (e: IOException) {
                    null // no network, or the phone's geocoding service failed
                } catch (e: IllegalArgumentException) {
                    null
                }
            }
        }
}

/** The Activity behind a Compose LocalContext, for permission rationale checks. */
internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
