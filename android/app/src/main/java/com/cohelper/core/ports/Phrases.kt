package com.cohelper.core.ports

import com.cohelper.core.model.Lang

/**
 * Every fixed sentence the app speaks or shows. The values live in core/i18n/PhraseTable.kt.
 *
 * - SECOND_CONFIRM takes no arguments ("Are you sure? Say yes and I will go ahead.").
 * - CONFIRM_GENERIC takes {0} = the button text and amount ("Shall I press '{0}'?").
 * - PLACE_UNKNOWN {0} = destination; RIDE_SUMMARY {0} ride, {1} fare, {2} arrival time;
 *   RIDE_BOOKED {0} ride, {1} arrival time; CART_SUMMARY {0} items, {1} total; ORDER_PLACED {0} app;
 *   ROUTE_OPENED {0} destination, {1} route time (may be ""); REMINDER_PROMPT and REMINDER_REPEAT {0} label.
 * - Hindi values avoid gendered first-person verbs (prefer "रोक दिया है" over "रुक गया").
 */
enum class PhraseKey {
    TAP_TO_SPEAK, LISTENING, THINKING, TYPE_OR_FLOW_HINT, YES_LABEL, NO_LABEL,
    MISHEARD_LABEL, STOP_LABEL, SECOND_CONFIRM, CONFIRM_GENERIC, STOPPED, TRY_AGAIN, CANCELLED_OK, NETWORK_PROBLEM,
    SERVICE_OFF, NOT_ALLOWED_PAYMENT, CASH_UNAVAILABLE, OVER_CAP, REHEARSAL_DONE, PLACE_UNKNOWN,
    RIDE_SUMMARY, RIDE_BOOKED, CART_SUMMARY, ORDER_PLACED, ROUTE_OPENED, REMINDER_PROMPT,
    REMINDER_REPEAT, REMINDER_TAKEN_LABEL, OFFER_1930, SCAM_FALLBACK_ADVICE, LANGUAGE_FALLBACK, DONE_GENERIC,
    TODAY_LOG_LABEL, ELDERLINE_LABEL, SEND_LABEL, LOG_EMPTY, LOG_PENDING, IMPORTANT_LABEL, BACK_LABEL,
    REMINDER_MISSED, SCAM_LOG_LIKELY, SCAM_LOG_SUSPICIOUS, SCAM_LOG_LOOKS_SAFE, SETUP_LABEL,
}

interface Phrases {
    /** {0}, {1} placeholders are filled from [args]. A language without the phrase falls back to English. */
    fun get(key: PhraseKey, lang: Lang, vararg args: String): String
}
