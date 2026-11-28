// ElevenLabs text to speech behind /tts (CH-31): POST /v1/text-to-speech/{voice_id} for MP3 at
// 44.1 kHz and 64 kbps. The default model is eleven_v4_turbo, at the speed the phone asks for
// (0.85 by default). Flash models are refused: Flash v2.5 speaks only Hindi and Tamil of the
// eleven reply languages (plan > Global Constraints > Speech defaults). Field names were checked
// against the ElevenLabs API reference on 2026-11-28.
import type { Lang } from "./contracts/types.ts";
import { ProviderError } from "./http.ts";
import { elevenLabsFetch } from "./stt_elevenlabs.ts";
import type { Tts, TtsResult } from "./tts.ts";

export const ELEVENLABS_TTS_URL = "https://api.elevenlabs.io/v1/text-to-speech/";
/** MP3 at 44.1 kHz and 64 kbps: small enough for a phone on a weak network. */
export const ELEVENLABS_OUTPUT_FORMAT = "mp3_44100_64";

/** True for the Flash models (eleven_flash_v2, eleven_flash_v2_5), which ElevenLabsTts refuses. */
export function isFlashModel(model: string): boolean {
  return model.trim().toLowerCase().startsWith("eleven_flash");
}

/**
 * True when the model's docs list language enforcement (`language_code`): the Eleven v4 family.
 * Other models get no language_code: multilingual_v2 does not support it at all.
 */
export function enforcesLanguage(model: string): boolean {
  return /^eleven_v4(_|$)/.test(model);
}

export class ElevenLabsTts implements Tts {
  readonly provider = "elevenlabs";
  /** The ElevenLabs voice id. */
  readonly voice: string;

  /** Throws for a Flash model (see isFlashModel). Tests pass their own `fetchFn`. */
  constructor(
    private readonly apiKey: string,
    readonly model: string,
    voiceId: string,
    private readonly fetchFn: typeof fetch = (input, init) => fetch(input, init),
  ) {
    if (!apiKey) throw new Error("ElevenLabsTts: the API key is empty");
    if (!model) throw new Error("ElevenLabsTts: the model id is empty");
    if (!voiceId) throw new Error("ElevenLabsTts: the voice id is empty");
    if (isFlashModel(model)) {
      throw new Error(
        `ElevenLabsTts: ${model} is a Flash model, which speaks only Hindi and Tamil of the reply languages; use eleven_v4_turbo`,
      );
    }
    this.voice = voiceId;
  }

  async synthesize(text: string, lang: Lang, speed: number): Promise<TtsResult> {
    const body: Record<string, unknown> = {
      text,
      model_id: this.model,
      voice_settings: { stability: 0.5, similarity_boost: 0.75, speed },
    };
    if (enforcesLanguage(this.model)) body.language_code = lang;
    const res = await elevenLabsFetch(
      this.fetchFn,
      `${ELEVENLABS_TTS_URL}${encodeURIComponent(this.voice)}?output_format=${ELEVENLABS_OUTPUT_FORMAT}`,
      {
        method: "POST",
        headers: { "xi-api-key": this.apiKey, "content-type": "application/json", accept: "audio/mpeg" },
        body: JSON.stringify(body),
      },
      "text-to-speech",
    );

    let audio: Uint8Array;
    try {
      audio = new Uint8Array(await res.arrayBuffer());
    } catch (e) {
      const why = e instanceof Error ? e.message : String(e);
      throw new ProviderError("elevenlabs", 0, `text-to-speech: the audio stopped arriving (${why})`);
    }
    if (audio.length === 0) throw new ProviderError("elevenlabs", res.status, "text-to-speech answered with no audio");
    return { audio, mime: "audio/mpeg" };
  }
}
