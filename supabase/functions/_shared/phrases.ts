// Fixed sentences the server speaks without asking a model: the apology when a model reply stays
// invalid, the stop acknowledgement, and so on. English and Hindi for now; CH-53 adds the other
// reply languages. Hindi avoids gendered first-person verbs ("रोक दिया है", not "रुक गया").
import type { Lang } from "./contracts/types.ts";

export type PhraseKey = "apology" | "network" | "no_payment" | "stopped";

const PHRASES: Record<PhraseKey, { en: string } & Partial<Record<Lang, string>>> = {
  apology: {
    en: "Sorry, I could not understand that. Please say it again.",
    hi: "माफ़ कीजिए, बात समझ नहीं आई। कृपया फिर से बोलिए।",
  },
  network: {
    en: "The internet is not working right now. Please try again in a little while.",
    hi: "अभी इंटरनेट ठीक से नहीं चल रहा है। थोड़ी देर बाद फिर से कोशिश कीजिए।",
  },
  no_payment: {
    en: "Co-helper never handles money or payments. Please ask your family to help with this.",
    hi: "Co-helper पैसे या पेमेंट का काम कभी नहीं करता। इसके लिए अपने परिवार से मदद लीजिए।",
  },
  stopped: {
    en: "Okay, I have stopped.",
    hi: "ठीक है, रोक दिया है।",
  },
};

/** The phrase in `lang`, or in English when that language has no translation yet. */
export function phrase(key: PhraseKey, lang: Lang): string {
  const entry = PHRASES[key];
  return entry[lang] ?? entry.en;
}
