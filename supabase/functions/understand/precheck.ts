// Replies that need no model (plan > Global Constraints: "Ruko" stops any task at once). The
// handler answers these straight away: a blank transcript gets the apology, and a transcript made
// only of stop words gets the stop acknowledgement, both in the request's reply_language.
import type { Intent, Lang, UnderstandRequest, UnderstandResponse } from "../_shared/contracts/types.ts";
import { phrase } from "../_shared/phrases.ts";

/**
 * CH-14's STOP list (YesNoParser on the phone), so the phone and the server stop on the same words.
 * The last three are the Devanagari forms of roko, band karo and bas karo: speech-to-text writes
 * Hindi speech in Devanagari, so the Latin forms alone would miss them (CH-14 adds them as well).
 * The second row mirrors the forms CH-14's YesNoParser added: phrases that end in "kar do" or "do",
 * which would otherwise read as a request, and more ways to say stop or wait.
 * A phrase such as "band karo" counts as one stop word.
 */
export const STOP_WORDS: readonly string[] = [
  "ruko", "rukiye", "roko", "stop", "band karo", "bas karo", "रुको", "रुकिए", "நிறுத்து", "থামো", "ఆపు",
  "थांबा", "થોભો", "ನಿಲ್ಲಿಸು", "നിർത്തൂ", "ਰੁਕੋ", "ରୁହ", "रोको", "बंद करो", "बस करो",
  "band kar do", "bas kar do", "बंद कर दो", "बस कर दो", "rok do", "रोक दो", "ruk", "रुक", "रुकिये", "wait", "स्टॉप",
];

/**
 * Lower case, in NFC, with format characters (zero-width joiners) dropped, punctuation and
 * symbols (the danda "।" among them) turned into spaces, and runs of spaces collapsed. Letters
 * and the vowel signs of Indic scripts are kept as they are.
 */
function normalize(text: string): string {
  return text
    .normalize("NFC")
    .toLowerCase()
    .replace(/\p{Cf}/gu, "")
    .replace(/[\p{P}\p{S}]/gu, " ")
    .replace(/\s+/gu, " ")
    .trim();
}

function escapeRegExp(s: string): string {
  return s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
}

/** A normalized transcript that is one or more stop words and nothing else: "ruko", "ruko ruko". */
const ONLY_STOP_WORDS = (() => {
  const alternatives = STOP_WORDS.map((w) => escapeRegExp(normalize(w))).join("|");
  return new RegExp(`^(?:${alternatives})(?: (?:${alternatives}))*$`, "u");
})();

/** True when the transcript is only stop words. A stop word inside a longer request does not count. */
function isOnlyStopWords(transcript: string): boolean {
  return ONLY_STOP_WORDS.test(normalize(transcript));
}

/** A reply that asks for no confirmation and carries no slots. */
function fixedReply(intent: Intent, say: string, lang: Lang): UnderstandResponse {
  return { intent, slots: {}, reply_language: lang, say, needs_confirmation: false, clarifying_question: null };
}

/** "Sorry, please say it again" as an unknown intent: for a blank transcript or a reply that stays invalid. */
export function apologyReply(lang: Lang): UnderstandResponse {
  return fixedReply("unknown", phrase("apology", lang), lang);
}

/**
 * The reply for a request the model need not see, or null when the model must answer:
 * - a transcript that is blank after trimming gets `unknown` with the apology phrase;
 * - a transcript that is entirely stop words gets `stop` with the stopped phrase.
 */
export function precheck(req: UnderstandRequest): UnderstandResponse | null {
  const lang = req.reply_language;
  if (req.transcript.trim() === "") return apologyReply(lang);
  if (isOnlyStopWords(req.transcript)) return fixedReply("stop", phrase("stopped", lang), lang);
  return null;
}
