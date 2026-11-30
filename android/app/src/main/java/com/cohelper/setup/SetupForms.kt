package com.cohelper.setup

import com.cohelper.core.model.Lang
import java.util.Locale

// The pure parts of the setup screens: the step order and the input rules. Unit-tested on the JVM.

/** The wizard's screens, in the card's order. ROLE is the "who uses this phone" question. */
enum class SetupStep {
    ROLE, WELCOME, PAIR, PERMISSIONS, PLACES, REMINDERS, SAFETY, DONE;

    fun next(): SetupStep? = entries.getOrNull(ordinal + 1)
    fun previous(): SetupStep? = entries.getOrNull(ordinal - 1)

    companion object {
        fun resume(savedStep: String?): SetupStep =
            entries.firstOrNull { it.name == savedStep } ?: WELCOME
    }
}

/** Each reply language in its own script, for the home-language picker, plus its English name for the child. */
object LanguageNames {

    fun native(lang: Lang): String = when (lang) {
        Lang.HI -> "हिन्दी"
        Lang.EN -> "English"
        Lang.BN -> "বাংলা"
        Lang.TA -> "தமிழ்"
        Lang.TE -> "తెలుగు"
        Lang.MR -> "मराठी"
        Lang.GU -> "ગુજરાતી"
        Lang.KN -> "ಕನ್ನಡ"
        Lang.ML -> "മലയാളം"
        Lang.PA -> "ਪੰਜਾਬੀ"
        Lang.OR -> "ଓଡ଼ିଆ"
    }

    fun english(lang: Lang): String = when (lang) {
        Lang.HI -> "Hindi"
        Lang.EN -> "English"
        Lang.BN -> "Bengali"
        Lang.TA -> "Tamil"
        Lang.TE -> "Telugu"
        Lang.MR -> "Marathi"
        Lang.GU -> "Gujarati"
        Lang.KN -> "Kannada"
        Lang.ML -> "Malayalam"
        Lang.PA -> "Punjabi"
        Lang.OR -> "Odia"
    }

    /** "हिन्दी (Hindi)", or just "English". */
    fun label(lang: Lang): String =
        if (native(lang) == english(lang)) native(lang) else "${native(lang)} (${english(lang)})"
}

/** Reminder times as typed by the child: "8:00, 20.30" becomes ["08:00", "20:30"]. */
object ReminderTimes {

    const val MAX = 4

    private val TIME = Regex("""^(\d{1,2})[:.](\d{2})$""")
    private val SEPARATORS = Regex("""[,;\s]+""")

    /**
     * Success: 1 to [MAX] distinct "HH:mm" times, sorted. Failure: an IllegalArgumentException whose
     * message the screen shows as it is.
     */
    fun parse(text: String): Result<List<String>> {
        val tokens = text.split(SEPARATORS).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return failure("Type at least one time, like 08:00")
        val times = mutableListOf<String>()
        for (token in tokens) {
            times += normalize(token) ?: return failure("'$token' is not a time. Use 24-hour HH:mm, like 08:00 or 20:30")
        }
        val distinct = times.distinct().sorted()
        if (distinct.size > MAX) return failure("At most $MAX times per reminder")
        return Result.success(distinct)
    }

    private fun normalize(token: String): String? {
        val m = TIME.matchEntire(token) ?: return null
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        if (h > 23 || min > 59) return null
        return "%02d:%02d".format(Locale.ROOT, h, min) // ROOT: a Marathi phone would otherwise write Devanagari digits
    }

    private fun failure(message: String): Result<List<String>> = Result.failure(IllegalArgumentException(message))
}

/** The spending cap in rupees (plan > Decisions 10: default 1,500; the family can change it). */
object SpendingCap {

    const val MAX_INR = 100_000

    /** "1500", "₹ 2,000" or "1,00,000" to rupees; null unless it is a whole number from 1 to [MAX_INR]. */
    fun parse(text: String): Int? {
        val digits = text.trim().removePrefix("₹").replace(",", "").trim()
        if (digits.isEmpty() || !digits.all { it in '0'..'9' } || digits.length > 7) return null
        return digits.toInt().takeIf { it in 1..MAX_INR }
    }

    /** Indian grouping: 1500 is "₹1,500" and 124000 is "₹1,24,000". */
    fun format(inr: Int): String {
        val s = inr.toString()
        if (s.length <= 3) return "₹$s"
        val last3 = s.takeLast(3)
        val rest = s.dropLast(3)
        val groups = rest.reversed().chunked(2).joinToString(",").reversed()
        return "₹$groups,$last3"
    }
}
