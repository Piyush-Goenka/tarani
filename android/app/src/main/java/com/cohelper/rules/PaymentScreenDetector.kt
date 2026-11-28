package com.cohelper.rules

import com.cohelper.core.model.ScreenSnapshot

/** A screen that asks for a UPI PIN, an OTP, a CVV, a card number or net banking. The agent never acts on one. */
object PaymentScreenDetector {

    val PATTERN = Regex("(?i)upi pin|enter (your )?pin|\\bcvv\\b|\\botp\\b|one[- ]time password|card number|net ?banking|पिन|ओटीपी")

    /** True when any node's text or desc matches [PATTERN]. */
    fun isPaymentScreen(s: ScreenSnapshot): Boolean =
        s.nodes.any { PATTERN.containsMatchIn(it.text) || PATTERN.containsMatchIn(it.desc) }
}
