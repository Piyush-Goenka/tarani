// ElevenLabs Scribe behind /stt (CH-31): POST /v1/speech-to-text with a multipart form. The
// language goes out only when the phone sends a hint, so by default Scribe detects it (plan >
// Global Constraints > Speech defaults). Field names were checked against the ElevenLabs API
// reference on 2026-11-28. tts_elevenlabs.ts reuses elevenLabsFetch from here.
import type { Lang } from "./contracts/types.ts";
import { ProviderError } from "./http.ts";
import type { Stt, SttResult } from "./stt.ts";

export const ELEVENLABS_STT_URL = "https://api.elevenlabs.io/v1/speech-to-text";

export class ElevenLabsStt implements Stt {
  readonly provider = "elevenlabs";

  /** `model` is a Scribe model id such as "scribe_v2". Tests pass their own `fetchFn`. */
  constructor(
    private readonly apiKey: string,
    readonly model: string,
    private readonly fetchFn: typeof fetch = (input, init) => fetch(input, init),
  ) {
    if (!apiKey) throw new Error("ElevenLabsStt: the API key is empty");
    if (!model) throw new Error("ElevenLabsStt: the model id is empty");
  }

  async transcribe(audio: Uint8Array, mime: string, hint: Lang | null): Promise<SttResult> {
    const form = new FormData();
    form.append("model_id", this.model);
    // slice() copies into a plain ArrayBuffer, which Blob's typing requires (at most 1.5 MB).
    form.append("file", new Blob([audio.slice()], { type: mime }), mime === "audio/wav" ? "audio.wav" : "audio");
    if (hint !== null) form.append("language_code", hint);
    const res = await elevenLabsFetch(
      this.fetchFn,
      ELEVENLABS_STT_URL,
      { method: "POST", headers: { "xi-api-key": this.apiKey }, body: form },
      "speech-to-text",
    );

    let reply: Record<string, unknown> | null = null;
    try {
      reply = await res.json();
    } catch {
      // Not JSON: reported below as a reply without text.
    }
    const text = reply?.text;
    if (typeof text !== "string") {
      throw new ProviderError("elevenlabs", res.status, "speech-to-text answered without a text field");
    }
    const code = reply?.language_code;
    const probability = reply?.language_probability;
    return {
      text: text.trim(),
      raw_language: typeof code === "string" && code.trim() !== "" ? code.trim() : null,
      confidence: typeof probability === "number" && Number.isFinite(probability)
        ? Math.min(1, Math.max(0, probability))
        : 0,
    };
  }
}

/**
 * One ElevenLabs request through `fetchFn`, with every failure as a ProviderError("elevenlabs"):
 * status 0 when no response came back, otherwise ElevenLabs' own status and the start of its
 * error body. errorResponse answers 429 as rate_limited and anything else as 502 provider_error.
 */
export async function elevenLabsFetch(
  fetchFn: typeof fetch,
  url: string,
  init: RequestInit,
  what: string,
): Promise<Response> {
  let res: Response;
  try {
    res = await fetchFn(url, init);
  } catch (e) {
    throw new ProviderError("elevenlabs", 0, `${what}: no response (${e instanceof Error ? e.message : String(e)})`);
  }
  if (!res.ok) {
    const detail = (await res.text().catch(() => "")).trim().slice(0, 300);
    throw new ProviderError("elevenlabs", res.status, `${what} answered ${res.status}${detail ? `: ${detail}` : ""}`);
  }
  return res;
}
