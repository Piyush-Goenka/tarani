// https://docs.sarvam.ai/api-reference/speech-to-text/transcribe
import type { Lang } from "./contracts/types.ts";
import { ProviderError } from "./http.ts";
import { sarvamLanguage, sarvamPost } from "./sarvam.ts";
import type { Stt, SttResult } from "./stt.ts";

export class SarvamStt implements Stt {
  readonly provider = "sarvam";

  constructor(
    private readonly apiKey: string,
    private readonly fetchFn: typeof fetch = (input, init) => fetch(input, init),
  ) {}

  async transcribe(
    audio: Uint8Array,
    mime: string,
    hint: Lang | null,
  ): Promise<SttResult> {
    const form = new FormData();
    form.set("file", new Blob([audio.slice()], { type: mime }), "audio.wav");
    form.set("model", "saaras:v4");
    form.set("language_code", hint === null ? "unknown" : sarvamLanguage(hint));
    form.set("mode", "codemix");
    const { transcript, language_code, language_probability } = await sarvamPost(
      this.fetchFn,
      this.apiKey,
      "speech-to-text",
      form,
    );
    if (typeof transcript !== "string") {
      throw new ProviderError(
        "sarvam",
        502,
        "speech-to-text answered without a transcript",
      );
    }

    const language = typeof language_code === "string" ? language_code.trim() || null : null;
    // Saaras can omit the probability when a hint was provided. Keep CH-37's 0.8 fallback.
    const confidence = typeof language_probability === "number" &&
        Number.isFinite(language_probability)
      ? Math.max(0, Math.min(1, language_probability))
      : 0.8;
    return {
      text: transcript.trim(),
      raw_language: language,
      confidence: language ? confidence : 0,
    };
  }
}
