package com.cohelper.core.i18n

import com.cohelper.core.model.Lang
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.PhraseKey.CANCELLED_OK
import com.cohelper.core.ports.PhraseKey.CART_SUMMARY
import com.cohelper.core.ports.PhraseKey.CASH_UNAVAILABLE
import com.cohelper.core.ports.PhraseKey.CONFIRM_GENERIC
import com.cohelper.core.ports.PhraseKey.DONE_GENERIC
import com.cohelper.core.ports.PhraseKey.ELDERLINE_LABEL
import com.cohelper.core.ports.PhraseKey.LANGUAGE_FALLBACK
import com.cohelper.core.ports.PhraseKey.LISTENING
import com.cohelper.core.ports.PhraseKey.MISHEARD_LABEL
import com.cohelper.core.ports.PhraseKey.NETWORK_PROBLEM
import com.cohelper.core.ports.PhraseKey.NOT_ALLOWED_PAYMENT
import com.cohelper.core.ports.PhraseKey.NO_LABEL
import com.cohelper.core.ports.PhraseKey.OFFER_1930
import com.cohelper.core.ports.PhraseKey.ORDER_PLACED
import com.cohelper.core.ports.PhraseKey.OVER_CAP
import com.cohelper.core.ports.PhraseKey.PLACE_UNKNOWN
import com.cohelper.core.ports.PhraseKey.REHEARSAL_DONE
import com.cohelper.core.ports.PhraseKey.REMINDER_PROMPT
import com.cohelper.core.ports.PhraseKey.REMINDER_REPEAT
import com.cohelper.core.ports.PhraseKey.REMINDER_TAKEN_LABEL
import com.cohelper.core.ports.PhraseKey.RIDE_BOOKED
import com.cohelper.core.ports.PhraseKey.RIDE_SUMMARY
import com.cohelper.core.ports.PhraseKey.ROUTE_OPENED
import com.cohelper.core.ports.PhraseKey.SCAM_FALLBACK_ADVICE
import com.cohelper.core.ports.PhraseKey.SECOND_CONFIRM
import com.cohelper.core.ports.PhraseKey.SERVICE_OFF
import com.cohelper.core.ports.PhraseKey.STOPPED
import com.cohelper.core.ports.PhraseKey.STOP_LABEL
import com.cohelper.core.ports.PhraseKey.TAP_TO_SPEAK
import com.cohelper.core.ports.PhraseKey.THINKING
import com.cohelper.core.ports.PhraseKey.TODAY_LOG_LABEL
import com.cohelper.core.ports.PhraseKey.TRY_AGAIN
import com.cohelper.core.ports.PhraseKey.TYPE_OR_FLOW_HINT
import com.cohelper.core.ports.PhraseKey.YES_LABEL

/**
 * Rules for every value: short enough to speak in under 5 seconds, polite register, the same {n}
 * placeholders as English, no em dash, and in Hindi no gendered first-person verbs ("रोक दिया है",
 * not "रुक गया"). The yes, no, stop and misheard labels use words the yes/no parser recognises, so a
 * parent who reads a button aloud is understood.
 */
object PhraseTable {

    val EN: Map<PhraseKey, String> = mapOf(
        TAP_TO_SPEAK to "Tap to speak",
        LISTENING to "Listening...",
        THINKING to "Thinking...",
        TYPE_OR_FLOW_HINT to "Or type here (Wispr Flow works too)",
        YES_LABEL to "Yes",
        NO_LABEL to "No",
        MISHEARD_LABEL to "Heard wrong",
        STOP_LABEL to "Stop",
        SECOND_CONFIRM to "Are you sure? Say yes and I will go ahead.",
        CONFIRM_GENERIC to "Shall I press '{0}'?",
        STOPPED to "Okay, I have stopped.",
        TRY_AGAIN to "Sorry, that did not work. Please try again.",
        CANCELLED_OK to "Okay, I have cancelled it.",
        NETWORK_PROBLEM to "The internet is not working right now. Please try again in a little while.",
        SERVICE_OFF to "Co-helper's screen permission is turned off. Please ask your family to turn it on again in Settings.",
        NOT_ALLOWED_PAYMENT to "I never handle money or UPI. Please call your family for this.",
        CASH_UNAVAILABLE to "Cash payment is not available here, so I have stopped.",
        OVER_CAP to "This costs more than the limit your family set, so I have stopped.",
        REHEARSAL_DONE to "Practice run complete. Nothing was booked or ordered.",
        PLACE_UNKNOWN to "I don't know the place '{0}' yet. Please ask your family to save it.",
        RIDE_SUMMARY to "{0} for {1}, arriving in {2}. Shall I book it?",
        RIDE_BOOKED to "Your {0} is booked. It will arrive in about {1}.",
        CART_SUMMARY to "Your order: {0}. Total {1}, cash on delivery. Shall I place the order?",
        ORDER_PLACED to "Your order is placed on {0}. Please pay cash when it arrives.",
        ROUTE_OPENED to "Directions to {0} are on the screen. {1}",
        REMINDER_PROMPT to "It is time for your medicine: {0}.",
        REMINDER_REPEAT to "Reminder again: please take {0} now.",
        REMINDER_TAKEN_LABEL to "Taken",
        OFFER_1930 to "This looks like a fraud. Shall I open the dialer for the cyber helpline 1930?",
        SCAM_FALLBACK_ADVICE to "Do not share any OTP, do not click any link, and call 1930 if money was taken.",
        LANGUAGE_FALLBACK to "That language is not available yet, so I will reply in English.",
        DONE_GENERIC to "Done.",
        TODAY_LOG_LABEL to "What happened today",
        ELDERLINE_LABEL to "Call Elderline 14567",
        PhraseKey.SEND_LABEL to "Send",
        PhraseKey.LOG_EMPTY to "Nothing yet today.",
        PhraseKey.LOG_PENDING to "Waiting to send to your family: {0}. Sending as soon as the internet works.",
        PhraseKey.IMPORTANT_LABEL to "Important",
        PhraseKey.BACK_LABEL to "Back",
        PhraseKey.REMINDER_MISSED to "Missed medicine: {0}",
        PhraseKey.SCAM_LOG_LIKELY to "You checked a message: it looks like a scam.",
        PhraseKey.SCAM_LOG_SUSPICIOUS to "You checked a message: please be careful with it.",
        PhraseKey.SCAM_LOG_LOOKS_SAFE to "You checked a message: it looks safe.",
        PhraseKey.SETUP_LABEL to "Settings",
    )

    val HI: Map<PhraseKey, String> = mapOf(
        TAP_TO_SPEAK to "बोलने के लिए दबाइए",
        LISTENING to "बोलिए...",
        THINKING to "जवाब तैयार हो रहा है...",
        TYPE_OR_FLOW_HINT to "या यहाँ लिखिए (Wispr Flow से भी)",
        YES_LABEL to "हाँ",
        NO_LABEL to "नहीं",
        MISHEARD_LABEL to "गलत सुना",
        STOP_LABEL to "रुकिए",
        SECOND_CONFIRM to "पक्का? हाँ बोलिए तो मैं आगे बढ़ूँ।",
        CONFIRM_GENERIC to "क्या मैं '{0}' दबा दूँ?",
        STOPPED to "ठीक है, रोक दिया है।",
        TRY_AGAIN to "माफ़ कीजिए, यह नहीं हो पाया। फिर से कोशिश कीजिए।",
        CANCELLED_OK to "ठीक है, रद्द कर दिया है।",
        NETWORK_PROBLEM to "अभी इंटरनेट नहीं चल रहा है। थोड़ी देर बाद फिर से कोशिश कीजिए।",
        SERVICE_OFF to "Co-helper की स्क्रीन वाली अनुमति बंद है। परिवार से कहिए कि सेटिंग में इसे फिर से चालू कर दें।",
        NOT_ALLOWED_PAYMENT to "पैसे या UPI का काम मुझसे नहीं होगा। इसके लिए परिवार को फ़ोन कीजिए।",
        CASH_UNAVAILABLE to "यहाँ नकद में भुगतान नहीं हो सकता, इसलिए काम रोक दिया है।",
        OVER_CAP to "यह परिवार की तय की हुई सीमा से महँगा है, इसलिए काम रोक दिया है।",
        REHEARSAL_DONE to "अभ्यास पूरा हुआ। कुछ भी बुक या ऑर्डर नहीं किया गया।",
        PLACE_UNKNOWN to "'{0}' जगह अभी सेव नहीं है। परिवार से इसे जोड़ने के लिए कहिए।",
        RIDE_SUMMARY to "{0}, किराया {1}, आने में {2}। बुक कर दूँ?",
        RIDE_BOOKED to "{0} की बुकिंग हो गई है। आने में लगभग {1} लगेंगे।",
        CART_SUMMARY to "आपका सामान: {0}। कुल {1}, सामान आने पर नकद देना है। ऑर्डर कर दूँ?",
        ORDER_PLACED to "{0} पर ऑर्डर हो गया है। सामान आने पर नकद दीजिए।",
        ROUTE_OPENED to "{0} का रास्ता स्क्रीन पर खुल गया है। {1}",
        REMINDER_PROMPT to "{0} लेने का समय हो गया है।",
        REMINDER_REPEAT to "{0} का समय निकल रहा है। कृपया अभी ले लीजिए।",
        REMINDER_TAKEN_LABEL to "ले लिया",
        OFFER_1930 to "यह धोखाधड़ी लग रही है। क्या मैं साइबर हेल्पलाइन 1930 का नंबर मिला दूँ?",
        SCAM_FALLBACK_ADVICE to "किसी को OTP मत बताइए, किसी लिंक पर क्लिक मत कीजिए, और अगर पैसे कट गए हों तो 1930 पर फ़ोन कीजिए।",
        LANGUAGE_FALLBACK to "वह भाषा अभी उपलब्ध नहीं है, इसलिए जवाब हिंदी में मिलेगा।",
        DONE_GENERIC to "हो गया।",
        TODAY_LOG_LABEL to "आज क्या किया",
        ELDERLINE_LABEL to "बुज़ुर्ग हेल्पलाइन 14567",
        PhraseKey.SEND_LABEL to "भेजिए",
        PhraseKey.LOG_EMPTY to "आज अभी तक कुछ नहीं हुआ है।",
        PhraseKey.LOG_PENDING to "परिवार को भेजना बाकी: {0}। इंटरनेट चलते ही भेज दिया जाएगा।",
        PhraseKey.IMPORTANT_LABEL to "ज़रूरी",
        PhraseKey.BACK_LABEL to "वापस",
        PhraseKey.REMINDER_MISSED to "दवा लेने की याद छूट गई: {0}",
        PhraseKey.SCAM_LOG_LIKELY to "आपने एक मैसेज जाँचा: यह धोखा लगता है।",
        PhraseKey.SCAM_LOG_SUSPICIOUS to "आपने एक मैसेज जाँचा: इससे सावधान रहिए।",
        PhraseKey.SCAM_LOG_LOOKS_SAFE to "आपने एक मैसेज जाँचा: यह ठीक लगता है।",
        PhraseKey.SETUP_LABEL to "सेटिंग",
    )

    /** Every language that has a table. Languages missing here fall back to [EN] key by key. */
    val ALL: Map<Lang, Map<PhraseKey, String>> = mapOf(
        Lang.EN to EN,
        Lang.HI to HI,
    ) + RegionalPhrases.ALL
}
