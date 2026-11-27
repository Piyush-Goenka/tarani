// Speech to text behind /stt (plan > Backend shapes). CH-31 replaces sttFromEnv with ElevenLabs
// Scribe (and CH-37 adds the Sarvam switch); until then every call fails with
// ProviderError("unwired", 501), which endpoints answer as 502.
import type { Lang } from "./contracts/types.ts";
import { env as defaultEnv, type Env } from "./env.ts";
import { ProviderError } from "./http.ts";

export interface SttResult {
  text: string;
  /** The provider's own language code, such as "hin"; normalizeLanguage maps it to a Lang. */
  raw_language: string | null;
  /** 0 to 1. */
  confidence: number;
}

export interface Stt {
  /** `hint` null lets the provider detect the language (the default). */
  transcribe(audio: Uint8Array, mime: string, hint: Lang | null): Promise<SttResult>;
}

/** The placeholder until CH-31: every call fails with ProviderError("unwired", 501). */
export class UnwiredStt implements Stt {
  transcribe(_audio: Uint8Array, _mime: string, _hint: Lang | null): Promise<SttResult> {
    return Promise.reject(new ProviderError("unwired", 501, "speech to text is not wired yet (CH-31)"));
  }
}

/** The configured provider. CH-31 replaces this: STT_PROVIDER "elevenlabs" (default) or "sarvam". */
export function sttFromEnv(_env: Env = defaultEnv): Stt {
  return new UnwiredStt();
}
