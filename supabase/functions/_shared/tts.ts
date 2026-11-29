// Text to speech behind /tts. ElevenLabs is the default; Sarvam Bulbul is optional.
import type { Lang, SpeechProvider } from "./contracts/types.ts";
import { type Env, env as defaultEnv, requireEnv } from "./env.ts";
import { ProviderError } from "./http.ts";
import { ElevenLabsTts } from "./tts_elevenlabs.ts";
import { SarvamTts } from "./tts_sarvam.ts";

export interface TtsResult {
  audio: Uint8Array;
  mime: "audio/mpeg" | "audio/wav";
}

export interface Tts {
  /** Who speaks; /tts reports it as `provider`. Unset means "elevenlabs". */
  readonly provider?: SpeechProvider;
  /** The provider's model and voice. /tts keys its cache on them, so changing either misses it. */
  readonly model?: string;
  readonly voice?: string;
  /** `speed` is 0.7 to 1.2; the app asks for 0.85. */
  synthesize(text: string, lang: Lang, speed: number): Promise<TtsResult>;
}

/** A placeholder for deps that never speak: every call fails with ProviderError("unwired", 501). */
export class UnwiredTts implements Tts {
  synthesize(_text: string, _lang: Lang, _speed: number): Promise<TtsResult> {
    return Promise.reject(new ProviderError("unwired", 501, "no text-to-speech provider is wired in"));
  }
}

/** The voice model when ELEVENLABS_TTS_MODEL is unset. Never a Flash model (ElevenLabsTts refuses them). */
export const DEFAULT_ELEVENLABS_TTS_MODEL = "eleven_v4_turbo";

/**
 * The configured provider. TTS_PROVIDER "elevenlabs" (the default) needs ELEVENLABS_API_KEY and
 * ELEVENLABS_VOICE_ID and reads ELEVENLABS_TTS_MODEL (default eleven_v4_turbo).
 * TTS_PROVIDER "sarvam" needs SARVAM_API_KEY. Throws on a missing setting, an unknown provider
 * or an ElevenLabs Flash model. deps.ts builds this on first use, so only that request fails
 * (a JSON 500).
 */
export function ttsFromEnv(env: Env = defaultEnv): Tts {
  const provider = (env("TTS_PROVIDER") ?? "elevenlabs").toLowerCase();
  switch (provider) {
    case "elevenlabs":
      return new ElevenLabsTts(
        requireEnv("ELEVENLABS_API_KEY", env),
        env("ELEVENLABS_TTS_MODEL") ?? DEFAULT_ELEVENLABS_TTS_MODEL,
        requireEnv("ELEVENLABS_VOICE_ID", env),
      );
    case "sarvam":
      return new SarvamTts(requireEnv("SARVAM_API_KEY", env));
    default:
      throw new Error(`TTS_PROVIDER "${provider}" is not supported; use "elevenlabs" or "sarvam"`);
  }
}
