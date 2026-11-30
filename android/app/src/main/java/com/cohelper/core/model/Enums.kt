package com.cohelper.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// The shared enums of contracts/schemas/common.schema.json. Each entry carries its wire value as
// `code` (the same string as its @SerialName), so code that builds log payloads or compares with
// JSON can use `Category.RIDE_REQUEST.code` instead of repeating the string.

/** A reply language. Any other language falls back to the home language. */
@Serializable
enum class Lang(val code: String) {
    @SerialName("hi") HI("hi"),
    @SerialName("en") EN("en"),
    @SerialName("bn") BN("bn"),
    @SerialName("ta") TA("ta"),
    @SerialName("te") TE("te"),
    @SerialName("mr") MR("mr"),
    @SerialName("gu") GU("gu"),
    @SerialName("kn") KN("kn"),
    @SerialName("ml") ML("ml"),
    @SerialName("pa") PA("pa"),
    @SerialName("or") OR("or");

    companion object {
        /** Our own two-letter code ("hi"), exactly as it appears in the contracts. */
        fun fromCode(code: String): Lang? = entries.firstOrNull { it.code == code }

        /**
         * A speech provider's language code ("hin", "hi-IN", "od-IN", "pa-Guru") mapped to a reply
         * language, following plan > Contracts v1 > Language code normalization. Matching ignores case
         * and treats "_" like "-". Any other code, and null, map to null: the caller then falls back
         * to the home language.
         */
        fun fromProviderCode(raw: String?): Lang? {
            if (raw == null) return null
            val key = raw.trim().replace('_', '-').lowercase()
            return PROVIDER_CODES[key]
        }

        private val PROVIDER_CODES: Map<String, Lang> = buildMap {
            fun add(lang: Lang, vararg codes: String) = codes.forEach { put(it.lowercase(), lang) }
            add(HI, "hi", "hin", "hi-IN")
            add(EN, "en", "eng", "en-IN", "en-US", "en-GB")
            add(BN, "bn", "ben", "bn-IN", "bn-BD")
            add(TA, "ta", "tam", "ta-IN")
            add(TE, "te", "tel", "te-IN")
            add(MR, "mr", "mar", "mr-IN")
            add(GU, "gu", "guj", "gu-IN")
            add(KN, "kn", "kan", "kn-IN")
            add(ML, "ml", "mal", "ml-IN")
            add(PA, "pa", "pan", "pa-IN", "pa-Guru")
            add(OR, "or", "ori", "ory", "od", "od-IN", "or-IN")
        }
    }
}

/** A consequential step. Each one needs two "yes" answers before it happens. */
@Serializable
enum class Category(val code: String) {
    @SerialName("ride_request") RIDE_REQUEST("ride_request"),
    @SerialName("order") ORDER("order"),
    @SerialName("booking") BOOKING("booking"),
    @SerialName("form_submit") FORM_SUBMIT("form_submit"),
    @SerialName("message_send") MESSAGE_SEND("message_send"),
    @SerialName("call") CALL("call");

    companion object {
        fun fromCode(code: String): Category? = entries.firstOrNull { it.code == code }
    }
}

/** What the parent asked for, as /understand classifies it. */
@Serializable
enum class Intent(val code: String) {
    @SerialName("ride") RIDE("ride"),
    @SerialName("grocery") GROCERY("grocery"),
    @SerialName("route") ROUTE("route"),
    @SerialName("form") FORM("form"),
    @SerialName("scam_check") SCAM_CHECK("scam_check"),
    @SerialName("reminder_ack") REMINDER_ACK("reminder_ack"),
    @SerialName("stop") STOP("stop"),
    @SerialName("smalltalk") SMALLTALK("smalltalk"),
    @SerialName("refuse_payment") REFUSE_PAYMENT("refuse_payment"),
    @SerialName("unknown") UNKNOWN("unknown");

    companion object {
        fun fromCode(code: String): Intent? = entries.firstOrNull { it.code == code }
    }
}

/** The kind of a family-log event. */
@Serializable
enum class EventKind(val code: String) {
    @SerialName("task_started") TASK_STARTED("task_started"),
    @SerialName("task_step") TASK_STEP("task_step"),
    @SerialName("confirmation_asked") CONFIRMATION_ASKED("confirmation_asked"),
    @SerialName("confirmation_given") CONFIRMATION_GIVEN("confirmation_given"),
    @SerialName("confirmation_denied") CONFIRMATION_DENIED("confirmation_denied"),
    @SerialName("action_blocked") ACTION_BLOCKED("action_blocked"),
    @SerialName("task_done") TASK_DONE("task_done"),
    @SerialName("task_failed") TASK_FAILED("task_failed"),
    @SerialName("task_stopped") TASK_STOPPED("task_stopped"),
    @SerialName("reminder_fired") REMINDER_FIRED("reminder_fired"),
    @SerialName("reminder_taken") REMINDER_TAKEN("reminder_taken"),
    @SerialName("reminder_missed") REMINDER_MISSED("reminder_missed"),
    @SerialName("scam_flagged") SCAM_FLAGGED("scam_flagged"),
    @SerialName("setup_changed") SETUP_CHANGED("setup_changed");

    companion object {
        fun fromCode(code: String): EventKind? = entries.firstOrNull { it.code == code }
    }
}

/** Family phones get a push notification only for HIGH (plan > Decisions 9). */
@Serializable
enum class Risk(val code: String) {
    @SerialName("none") NONE("none"),
    @SerialName("low") LOW("low"),
    @SerialName("high") HIGH("high");

    companion object {
        fun fromCode(code: String): Risk? = entries.firstOrNull { it.code == code }
    }
}
