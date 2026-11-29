// https://docs.sarvam.ai/api-reference/text-to-speech/convert
import type { Lang } from "./contracts/types.ts";
import { ProviderError } from "./http.ts";
import { sarvamLanguage, sarvamPost } from "./sarvam.ts";
import type { Tts, TtsResult } from "./tts.ts";

export class SarvamTts implements Tts {
  readonly provider = "sarvam";
  readonly model = "bulbul:v4-flash";
  readonly voice = "shubh_enhi_ads";

  constructor(
    private readonly apiKey: string,
    private readonly fetchFn: typeof fetch = (input, init) => fetch(input, init),
  ) {}

  async synthesize(
    text: string,
    lang: Lang,
    speed: number,
  ): Promise<TtsResult> {
    const { audios } = await sarvamPost(
      this.fetchFn,
      this.apiKey,
      "text-to-speech",
      {
        text,
        language_code: sarvamLanguage(lang),
        model: this.model,
        speaker: this.voice,
        pace: speed,
        output_audio_codec: "wav",
      },
    );
    const encoded = Array.isArray(audios) ? audios[0] : undefined;
    if (typeof encoded !== "string" || encoded.length === 0) {
      throw new ProviderError(
        "sarvam",
        502,
        "text-to-speech answered without audio",
      );
    }

    let decoded: string;
    try {
      decoded = atob(encoded);
    } catch {
      throw new ProviderError(
        "sarvam",
        502,
        "text-to-speech answered with invalid base64",
      );
    }
    if (!decoded.startsWith("RIFF") || decoded.slice(8, 12) !== "WAVE") {
      throw new ProviderError(
        "sarvam",
        502,
        "text-to-speech answered without a WAV header",
      );
    }
    const audio = new Uint8Array(decoded.length);
    for (let i = 0; i < decoded.length; i++) audio[i] = decoded.charCodeAt(i);
    return { audio, mime: "audio/wav" };
  }
}
