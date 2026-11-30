// Speech to text behind /stt. ElevenLabs Scribe is the default; Sarvam Saaras is optional.
import type { Lang, SpeechProvider } from "./contracts/types.ts";
import { type Env, env as defaultEnv, requireEnv } from "./env.ts";
import { ProviderError } from "./http.ts";
import { ElevenLabsStt } from "./stt_elevenlabs.ts";
import { SarvamStt } from "./stt_sarvam.ts";

export interface SttResult {
  text: string;
  /** The provider's own language code, such as "hin"; normalizeLanguage maps it to a Lang. */
  raw_language: string | null;
  /** 0 to 1. */
  confidence: number;
}

export interface Stt {
  /** Who transcribes; /stt reports it as `provider`. Unset means "elevenlabs". */
  readonly provider?: SpeechProvider;
  /** `hint` null lets the provider detect the language (the default). */
  transcribe(audio: Uint8Array, mime: string, hint: Lang | null): Promise<SttResult>;
}

/** A placeholder for deps that never transcribe: every call fails with ProviderError("unwired", 501). */
export class UnwiredStt implements Stt {
  transcribe(_audio: Uint8Array, _mime: string, _hint: Lang | null): Promise<SttResult> {
    return Promise.reject(new ProviderError("unwired", 501, "no speech-to-text provider is wired in"));
  }
}

/** The Scribe model when ELEVENLABS_STT_MODEL is unset. */
export const DEFAULT_ELEVENLABS_STT_MODEL = "scribe_v2";

/**
 * The configured provider. STT_PROVIDER "elevenlabs" (the default) needs ELEVENLABS_API_KEY and
 * reads ELEVENLABS_STT_MODEL (default scribe_v2). STT_PROVIDER "sarvam" needs SARVAM_API_KEY.
 * Throws on a missing key or an unknown provider. deps.ts builds this on first use, so only
 * that request fails (a JSON 500).
 */
export function sttFromEnv(env: Env = defaultEnv): Stt {
  const provider = (env("STT_PROVIDER") ?? "elevenlabs").toLowerCase();
  switch (provider) {
    case "elevenlabs":
      return new ElevenLabsStt(
        requireEnv("ELEVENLABS_API_KEY", env),
        env("ELEVENLABS_STT_MODEL") ?? DEFAULT_ELEVENLABS_STT_MODEL,
      );
    case "sarvam":
      return new SarvamStt(requireEnv("SARVAM_API_KEY", env));
    default:
      throw new Error(`STT_PROVIDER "${provider}" is not supported; use "elevenlabs" or "sarvam"`);
  }
}
