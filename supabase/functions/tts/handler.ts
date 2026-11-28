// POST /tts (plan > Contracts v1 > Endpoints): a prompt in the reply language in, audio out. The
// phone speaks the same short prompts again and again ("Haan ya nahi?"), so answers stay in an
// in-memory LRU cache of 200 entries per isolate, keyed by
// sha256Hex(provider|model|voice|lang|speed|text): a cache hit never reaches the provider.
import { requireDevice } from "../_shared/auth.ts";
import type { TtsResponse } from "../_shared/contracts/types.ts";
import type { Deps } from "../_shared/deps.ts";
import { errorResponse, json, ProviderError, readJson } from "../_shared/http.ts";
import { sha256Hex } from "../_shared/ids.ts";

/** How many answers the handler's cache keeps. */
export const TTS_CACHE_ENTRIES = 200;

/** A least-recently-used cache: past `capacity` entries, the one used longest ago goes. */
export class LruCache<V> {
  readonly #entries = new Map<string, V>();

  constructor(readonly capacity: number) {
    if (!Number.isInteger(capacity) || capacity < 1) {
      throw new RangeError(`LruCache: capacity must be a positive integer, got ${capacity}`);
    }
  }

  get size(): number {
    return this.#entries.size;
  }

  /** The value for `key`, which becomes the most recently used, or undefined. */
  get(key: string): V | undefined {
    if (!this.#entries.has(key)) return undefined;
    const value = this.#entries.get(key) as V;
    this.#entries.delete(key);
    this.#entries.set(key, value);
    return value;
  }

  set(key: string, value: V): void {
    this.#entries.delete(key);
    this.#entries.set(key, value);
    if (this.#entries.size > this.capacity) this.#entries.delete(this.#entries.keys().next().value as string);
  }

  clear(): void {
    this.#entries.clear();
  }
}

/** The cache behind every /tts request in this isolate. Tests pass their own cache to handle(). */
export const ttsCache = new LruCache<TtsResponse>(TTS_CACHE_ENTRIES);

export async function handle(req: Request, deps: Deps, cache: LruCache<TtsResponse> = ttsCache): Promise<Response> {
  try {
    await requireDevice(req, deps.repo);
    const { text, language, speed } = await readJson(req, "tts", "request");
    const tts = deps.tts;
    const provider = tts.provider ?? "elevenlabs";
    const key = await sha256Hex([provider, tts.model ?? "", tts.voice ?? "", language, speed, text].join("|"));
    const cached = cache.get(key);
    if (cached) return json(200, cached);

    const { audio, mime } = await tts.synthesize(text, language, speed);
    if (audio.length === 0) throw new ProviderError(provider, 502, "the provider returned no audio");
    const body: TtsResponse = { audio_b64: toBase64(audio), mime, provider };
    cache.set(key, body);
    return json(200, body);
  } catch (err) {
    return errorResponse(err);
  }
}

/** Standard base64 of `bytes`, built in chunks so a long clip stays within argument limits. */
function toBase64(bytes: Uint8Array): string {
  let binary = "";
  for (let i = 0; i < bytes.length; i += 0x8000) {
    binary += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  }
  return btoa(binary);
}
