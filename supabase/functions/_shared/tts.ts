// Text to speech behind /tts (plan > Backend shapes). CH-31 replaces ttsFromEnv with ElevenLabs
// eleven_v4_turbo (and CH-37 adds the Sarvam switch); until then every call fails with
// ProviderError("unwired", 501), which endpoints answer as 502.
import type { Lang } from "./contracts/types.ts";
import { env as defaultEnv, type Env } from "./env.ts";
import { ProviderError } from "./http.ts";

export interface TtsResult {
  audio: Uint8Array;
  mime: "audio/mpeg" | "audio/wav";
}

export interface Tts {
  /** `speed` is 0.7 to 1.2; the app asks for 0.85. */
  synthesize(text: string, lang: Lang, speed: number): Promise<TtsResult>;
}

/** The placeholder until CH-31: every call fails with ProviderError("unwired", 501). */
export class UnwiredTts implements Tts {
  synthesize(_text: string, _lang: Lang, _speed: number): Promise<TtsResult> {
    return Promise.reject(new ProviderError("unwired", 501, "text to speech is not wired yet (CH-31)"));
  }
}

/** The configured provider. CH-31 replaces this: TTS_PROVIDER "elevenlabs" (default) or "sarvam". */
export function ttsFromEnv(_env: Env = defaultEnv): Tts {
  return new UnwiredTts();
}
