package com.cohelper.core.allowlist

/**
 * The apps and URLs the agent may operate: a Kotlin mirror of contracts/allowlist.json, checked by
 * AllowlistContractTest. Change both together (CH-50 applies the device-spike corrections).
 */
object Allowlist {

    val packages: Set<String> = setOf(
        "com.ubercab", "com.olacabs.customer", "com.rapido.passenger",
        "com.grofers.customerapp", "com.zeptoconsumerapp", "in.swiggy.android",
        "com.google.android.apps.maps", "com.android.chrome", "com.practo.fabric",
        "com.cohelper.app",
    )

    val urlPrefixes: List<String> = listOf(
        "uber://", "https://m.uber.com/", "https://www.google.com/maps/",
        "https://maps.google.com/", "https://docs.google.com/forms/",
        "https://forms.gle/", "tel:1930", "tel:14567",
    )

    fun packageAllowed(pkg: String): Boolean = pkg in packages

    /**
     * True when [url] starts with an allowed prefix. A `tel:` entry names one number, so it must match
     * exactly: "tel:1930" allows the cyber helpline, never "tel:19301234".
     */
    fun urlAllowed(url: String): Boolean = urlPrefixes.any { prefix ->
        if (prefix.startsWith("tel:")) url == prefix else url.startsWith(prefix)
    }
}
