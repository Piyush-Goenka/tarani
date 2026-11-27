// Provider language codes to our reply languages (plan > Contracts v1 > Language code
// normalization). Android's Lang.fromProviderCode follows the same table.
import type { Lang } from "./contracts/types.ts";

/** The provider codes each reply language accepts. Record<Lang, ...> makes it cover every Lang. */
const PROVIDER_CODES: Record<Lang, readonly string[]> = {
  hi: ["hi", "hin", "hi-IN"],
  en: ["en", "eng", "en-IN", "en-US", "en-GB"],
  bn: ["bn", "ben", "bn-IN", "bn-BD"],
  ta: ["ta", "tam", "ta-IN"],
  te: ["te", "tel", "te-IN"],
  mr: ["mr", "mar", "mr-IN"],
  gu: ["gu", "guj", "gu-IN"],
  kn: ["kn", "kan", "kn-IN"],
  ml: ["ml", "mal", "ml-IN"],
  pa: ["pa", "pan", "pa-IN", "pa-Guru"],
  or: ["or", "ori", "ory", "od", "od-IN", "or-IN"],
};

const BY_CODE = new Map<string, Lang>();
for (const [lang, codes] of Object.entries(PROVIDER_CODES) as [Lang, readonly string[]][]) {
  for (const code of codes) BY_CODE.set(code.toLowerCase(), lang);
}

/**
 * Our language for a provider's code, or null for any code outside the table (the caller then
 * falls back to the home language). Case, surrounding spaces and "_" for "-" are ignored.
 */
export function normalizeLanguage(raw: string | null | undefined): Lang | null {
  if (typeof raw !== "string") return null;
  return BY_CODE.get(raw.trim().toLowerCase().replaceAll("_", "-")) ?? null;
}
