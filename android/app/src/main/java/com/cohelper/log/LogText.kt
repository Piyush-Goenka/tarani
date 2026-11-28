package com.cohelper.log

import com.cohelper.core.model.Lang

/**
 * The log screen's own labels in the parent's language (the phrase table has no keys for them yet).
 * Hindi and English for now; every other language falls back to English, as the phrase table does.
 * CH-53 can move them into core/i18n/PhraseTable once matching PhraseKeys exist. Same rules as the
 * phrase table: no em dash, and no gendered first-person verbs in Hindi.
 */
internal object LogText {

    enum class Key {
        /** Shown when nothing was logged today. */
        NOTHING_YET,

        /** {0} = how many events are waiting for the network. */
        WAITING_TO_SEND,

        /** The text label of a high-risk row, so it is never marked by its red colour alone. */
        IMPORTANT,

        BACK,
    }

    private val EN: Map<Key, String> = mapOf(
        Key.NOTHING_YET to "Nothing yet today.",
        Key.WAITING_TO_SEND to "Waiting to send to your family: {0}. Sending as soon as the internet works.",
        Key.IMPORTANT to "Important",
        Key.BACK to "Back",
    )

    private val HI: Map<Key, String> = mapOf(
        Key.NOTHING_YET to "आज अभी तक कुछ नहीं हुआ है।",
        Key.WAITING_TO_SEND to "परिवार को भेजना बाकी: {0}। इंटरनेट चलते ही भेज दिया जाएगा।",
        Key.IMPORTANT to "ज़रूरी",
        Key.BACK to "वापस",
    )

    private val BY_LANG: Map<Lang, Map<Key, String>> = mapOf(Lang.EN to EN, Lang.HI to HI)

    /** The label in [lang], or in English when [lang] has none; {0}, {1} are filled from [args]. */
    fun get(key: Key, lang: Lang, vararg args: String): String {
        val template = BY_LANG[lang]?.get(key) ?: EN.getValue(key)
        return args.foldIndexed(template) { i, text, arg -> text.replace("{$i}", arg) }
    }
}
