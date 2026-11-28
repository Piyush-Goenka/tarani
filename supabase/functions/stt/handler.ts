// POST /stt (plan > Contracts v1 > Endpoints): the parent's 16 kHz WAV clip in; the transcript,
// our language code and a confidence out. The provider detects the language unless the phone
// sends hint_language (plan > Global Constraints > Speech defaults).
import { requireDevice } from "../_shared/auth.ts";
import { LIMITS, type SttResponse } from "../_shared/contracts/types.ts";
import type { Deps } from "../_shared/deps.ts";
import { errorResponse, HttpError, json, readJson } from "../_shared/http.ts";
import { normalizeLanguage } from "../_shared/lang.ts";

export async function handle(req: Request, deps: Deps): Promise<Response> {
  try {
    await requireDevice(req, deps.repo);
    const { audio_b64, mime, hint_language } = await readJson(req, "stt", "request");
    const audio = decodeAudio(audio_b64);
    const stt = deps.stt;
    const { text, raw_language, confidence } = await stt.transcribe(audio, mime, hint_language);
    const body: SttResponse = {
      text,
      language: normalizeLanguage(raw_language),
      raw_language,
      confidence,
      provider: stt.provider ?? "elevenlabs",
    };
    return json(200, body);
  } catch (err) {
    return errorResponse(err);
  }
}

/**
 * The clip's bytes. Throws HttpError 400 bad_request when audio_b64 is not base64 or holds no
 * bytes, and with the message "audio_too_large" when it decodes to more than
 * LIMITS.sttAudioMaxBytes (1,500,000). The schema's 2,000,000-character cap on audio_b64 already
 * stops most oversized clips; this is the byte-exact check.
 */
export function decodeAudio(b64: string): Uint8Array {
  let binary: string;
  try {
    binary = atob(b64);
  } catch {
    throw new HttpError(400, "bad_request", "audio_b64 is not valid base64");
  }
  if (binary.length > LIMITS.sttAudioMaxBytes) throw new HttpError(400, "bad_request", "audio_too_large");
  if (binary.length === 0) throw new HttpError(400, "bad_request", "audio_b64 holds no audio");
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}
