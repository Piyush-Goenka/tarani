package com.cohelper.flows.grocery

/**
 * The grocery apps the flow can order in. The package names are the allowlist's (contracts/allowlist.json);
 * CH-04 checks them on a real phone and CH-50 applies any correction here and in the allowlist together.
 */
enum class GroceryApp(val pkg: String, val label: String) {
    BLINKIT("com.grofers.customerapp", "Blinkit"),
    ZEPTO("com.zeptoconsumerapp", "Zepto"),
    ;

    companion object {
        /** The app GrocerySlots.app names ("blinkit" or "zepto", in any case); null for "any" or anything else. */
        fun fromSlot(app: String): GroceryApp? = entries.firstOrNull { it.name.equals(app.trim(), ignoreCase = true) }
    }
}
