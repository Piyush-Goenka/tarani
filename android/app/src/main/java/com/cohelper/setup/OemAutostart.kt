package com.cohelper.setup

/**
 * The phone makers whose battery savers stop background apps unless the user allows "autostart", and
 * the screens where that is allowed. Every package here is listed under `<queries>` in the manifest,
 * so the screen can be opened on Android 11 and later.
 */
object OemAutostart {

    enum class Oem { XIAOMI, OPPO, VIVO, OTHER }

    private val XIAOMI_BRANDS = setOf("xiaomi", "redmi", "poco")
    private val OPPO_BRANDS = setOf("oppo", "realme")
    private val VIVO_BRANDS = setOf("vivo")

    /** Build.MANUFACTURER (or Build.BRAND) to the phone family, ignoring case and spaces. */
    fun oemOf(manufacturer: String): Oem = when (manufacturer.trim().lowercase()) {
        in XIAOMI_BRANDS -> Oem.XIAOMI
        in OPPO_BRANDS -> Oem.OPPO
        in VIVO_BRANDS -> Oem.VIVO
        else -> Oem.OTHER
    }

    /**
     * (package, activity) candidates for the autostart screen, to try in order. Empty for any other
     * maker: the screen then falls back to App info.
     */
    fun components(manufacturer: String): List<Pair<String, String>> = when (oemOf(manufacturer)) {
        Oem.XIAOMI -> listOf("com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity")
        Oem.OPPO -> listOf("com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity")
        Oem.VIVO -> listOf("com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")
        Oem.OTHER -> emptyList()
    }
}
