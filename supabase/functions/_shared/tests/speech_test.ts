// CH-31: the /stt and /tts endpoints and the ElevenLabs adapters behind them. The handlers run
// against MemoryRepo and fake speech providers, and the adapters against a mocked fetch, so no
// test touches the network or needs a key.
import { assertEquals, assertInstanceOf, assertRejects, assertStringIncludes, assertThrows } from "@std/assert";
import { decodeAudio, handle as sttHandle } from "../../stt/handler.ts";
import { handle as ttsHandle, LruCache, TTS_CACHE_ENTRIES, ttsCache } from "../../tts/handler.ts";
import { type Lang, LIMITS, type TtsResponse } from "../contracts/types.ts";
import type { Deps } from "../deps.ts";
import { envFrom } from "../env.ts";
import { contractErrors, HttpError, ProviderError } from "../http.ts";
import { sha256Hex } from "../ids.ts";
import { MemoryRepo } from "../repo_memory.ts";
import { type Stt, sttFromEnv, type SttResult, UnwiredStt } from "../stt.ts";
import { ElevenLabsStt } from "../stt_elevenlabs.ts";
import { type Tts, ttsFromEnv, UnwiredTts } from "../tts.ts";
import { ElevenLabsTts } from "../tts_elevenlabs.ts";

const FIXTURES = new URL("../../../../contracts/fixtures/", import.meta.url);
const TOKEN = "tok";
const AUTH = { "x-device-token": TOKEN };
/** Stand-in MP3 bytes (an MPEG frame header and padding) from the fake and mocked providers. */
const MP3 = new Uint8Array([0xff, 0xfb, 0x90, 0x64, 0, 0, 0, 0]);

// ---------------------------------------------------------------------------------------------
// Helpers

// deno-lint-ignore no-explicit-any
function fixture(name: string): any {
  return JSON.parse(Deno.readTextFileSync(new URL(`${name}.json`, FIXTURES)));
}

/** The 16 kHz WAV clip inside the stt.request.hindi fixture. */
function wavBytes(): Uint8Array {
  return Uint8Array.from(atob(fixture("stt.request.hindi").audio_b64), (c) => c.charCodeAt(0));
}

function post(body: unknown, headers: Record<string, string> = AUTH): Request {
  return new Request("http://localhost/functions/v1/speech", {
    method: "POST",
    headers: { "content-type": "application/json", ...headers },
    body: JSON.stringify(body),
  });
}

/** Handler deps: a MemoryRepo whose one device has the token TOKEN, and fakes for the rest. */
async function deps(over: Partial<Deps> = {}): Promise<Deps> {
  const repo = new MemoryRepo();
  const family = await repo.createFamily({
    parent_name: "Test Parent",
    home_language: "hi",
    pair_code: "ABC234",
    view_key: "view-key-for-speech-tests",
  });
  await repo.createDevice({ family_id: family.id, token_hash: await sha256Hex(TOKEN), name: "Test phone" });
  return {
    repo,
    llm: { json: () => Promise.reject(new Error("the speech endpoints never call the model")) },
    stt: new UnwiredStt(),
    tts: new UnwiredTts(),
    alerter: { alert: () => Promise.resolve(false) },
    now: () => new Date("2026-11-28T05:30:00Z"),
    fetchFn: () => Promise.reject(new Error("the speech handlers never fetch directly")),
    env: envFrom({}),
    ...over,
  };
}

/** An Stt that records its calls and answers `result`. */
function fakeStt(result: SttResult) {
  const calls: { audio: Uint8Array; mime: string; hint: Lang | null }[] = [];
  const stt: Stt = {
    transcribe(audio, mime, hint) {
      calls.push({ audio, mime, hint });
      return Promise.resolve(result);
    },
  };
  return Object.assign(stt, { calls });
}

/** A Tts that records its calls and answers MP3. `over` replaces any member. */
function fakeTts(over: Partial<Tts> = {}) {
  const calls: { text: string; lang: Lang; speed: number }[] = [];
  const tts: Tts = {
    provider: "elevenlabs",
    model: "eleven_v4_turbo",
    voice: "voice-for-tests",
    synthesize(text, lang, speed) {
      calls.push({ text, lang, speed });
      return Promise.resolve({ audio: MP3, mime: "audio/mpeg" });
    },
    ...over,
  };
  return Object.assign(tts, { calls });
}

type MockFetch = typeof fetch & {
  calls: { url: string; init: RequestInit }[];
  lastUrl(): string;
  lastHeaders(): Headers;
  lastForm(): FormData;
  // deno-lint-ignore no-explicit-any
  lastJson(): any;
};

/**
 * A fetch that records every call and answers `reply` with `status`: a Uint8Array as audio, an
 * Error as a network failure (the call rejects with it), anything else as JSON.
 */
function mockFetch(reply: unknown, status = 200): MockFetch {
  const calls: { url: string; init: RequestInit }[] = [];
  const last = () => {
    const call = calls.at(-1);
    if (!call) throw new Error("fetch was never called");
    return call;
  };
  const f = (input: RequestInfo | URL, init: RequestInit = {}): Promise<Response> => {
    calls.push({ url: String(input), init });
    if (reply instanceof Error) return Promise.reject(reply);
    if (reply instanceof Uint8Array) {
      return Promise.resolve(
        new Response(new Uint8Array(reply), { status, headers: { "content-type": "audio/mpeg" } }),
      );
    }
    return Promise.resolve(
      new Response(JSON.stringify(reply), { status, headers: { "content-type": "application/json" } }),
    );
  };
  return Object.assign(f, {
    calls,
    lastUrl: () => last().url,
    lastHeaders: () => new Headers(last().init.headers),
    lastForm: () => last().init.body as FormData,
    lastJson: () => JSON.parse(last().init.body as string),
  }) as MockFetch;
}

/** Checks an error response against the contract and returns its message. */
async function assertError(res: Response, status: number, code: string): Promise<string> {
  const body = await res.json();
  assertEquals([res.status, body?.error?.code], [status, code], JSON.stringify(body));
  assertEquals(contractErrors("error", "response", body), []);
  return body.error.message;
}

/** Runs fn with console.error silenced: errorResponse logs the 500 and 502 errors it answers. */
async function quietly<T>(fn: () => T | Promise<T>): Promise<T> {
  const original = console.error;
  console.error = () => {};
  try {
    return await fn();
  } finally {
    console.error = original;
  }
}

// ---------------------------------------------------------------------------------------------
// The card's tests (CH-31 step 1)

Deno.test("stt normalizes the provider language", async () => {
  const res = await sttHandle(
    post(fixture("stt.request.hindi"), { "x-device-token": "tok" }),
    await deps({ stt: fakeStt({ text: "namaste", raw_language: "hin", confidence: 0.9 }) }),
  );
  assertEquals(res.status, 200);
  assertEquals((await res.json()).language, "hi");
});

Deno.test("stt rejects audio over 1.5 MB", async () => {
  const stt = fakeStt({ text: "", raw_language: null, confidence: 0 });
  const tooBig = btoa("\0".repeat(LIMITS.sttAudioMaxBytes + 1));
  const res = await sttHandle(post({ ...fixture("stt.request.hindi"), audio_b64: tooBig }), await deps({ stt }));
  await assertError(res, 400, "bad_request");
  assertEquals(stt.calls.length, 0);
});

Deno.test("stt requires a device token", async () => {
  const stt = fakeStt({ text: "namaste", raw_language: "hin", confidence: 0.9 });
  const wrongHeaders: Record<string, string>[] = [{}, { "x-device-token": "not-a-device" }];
  for (const headers of wrongHeaders) {
    await assertError(
      await sttHandle(post(fixture("stt.request.hindi"), headers), await deps({ stt })),
      401,
      "unauthorized",
    );
  }
  assertEquals(stt.calls.length, 0);
});

Deno.test("elevenlabs stt sends no language when hint is null", async () => {
  const f = mockFetch({ text: "x", language_code: "hin", language_probability: 0.8 });
  await new ElevenLabsStt("k", "scribe_v2", f).transcribe(wavBytes(), "audio/wav", null);
  assertEquals(f.lastForm().has("language_code"), false);
  assertEquals(f.lastHeaders().get("xi-api-key"), "k");
});

Deno.test("tts refuses Flash models", () => {
  assertThrows(() => new ElevenLabsTts("k", "eleven_flash_v2_5", "v"));
  assertThrows(() => new ElevenLabsTts("k", "eleven_flash_v2", "v"));
});

Deno.test("tts passes the requested speed", async () => {
  const request = fixture("tts.request.tamil");
  assertEquals(request.speed, 0.85);
  const f = mockFetch(MP3);
  const d = await deps({ tts: new ElevenLabsTts("k", "eleven_v4_turbo", "v", f) });
  assertEquals((await ttsHandle(post(request), d, new LruCache(TTS_CACHE_ENTRIES))).status, 200);
  assertEquals(f.lastJson().voice_settings.speed, 0.85);
});

Deno.test("tts cache hit skips the provider", async () => {
  const tts = fakeTts();
  const d = await deps({ tts });
  const cache = new LruCache<TtsResponse>(TTS_CACHE_ENTRIES);
  const first = await ttsHandle(post(fixture("tts.request.tamil")), d, cache);
  const second = await ttsHandle(post(fixture("tts.request.tamil")), d, cache);
  assertEquals([first.status, second.status], [200, 200]);
  assertEquals(tts.calls.length, 1);
  assertEquals(await second.json(), await first.json());
});

// ---------------------------------------------------------------------------------------------
// /stt, further

Deno.test("stt answers the contract's response and passes the clip, mime and hint through", async () => {
  const stt = fakeStt({ text: "हनुमान मंदिर के लिए ऑटो बुला दो", raw_language: "hin", confidence: 0.91 });
  const res = await sttHandle(post({ ...fixture("stt.request.hindi"), hint_language: "hi" }), await deps({ stt }));
  const body = await res.json();
  assertEquals(contractErrors("stt", "response", body), []);
  assertEquals(body, fixture("stt.response.hindi"));
  assertEquals(stt.calls.length, 1);
  assertEquals(stt.calls[0].audio, wavBytes());
  assertEquals([stt.calls[0].mime, stt.calls[0].hint], ["audio/wav", "hi"]);
});

Deno.test("stt keeps a language outside the eleven as raw_language, with language null", async () => {
  const stt = fakeStt({ text: "x", raw_language: "urd", confidence: 0.7 });
  const body = await (await sttHandle(post(fixture("stt.request.hindi")), await deps({ stt }))).json();
  assertEquals([body.language, body.raw_language], [null, "urd"]);
  assertEquals(contractErrors("stt", "response", body), []);
});

Deno.test("stt reports the provider of the Stt it used", async () => {
  const stt = Object.assign(fakeStt({ text: "x", raw_language: "ta", confidence: 0.8 }), {
    provider: "sarvam" as const,
  });
  const body = await (await sttHandle(post(fixture("stt.request.hindi")), await deps({ stt }))).json();
  assertEquals([body.provider, body.language], ["sarvam", "ta"]);
});

Deno.test("stt answers 400 when audio_b64 is not base64", async () => {
  const stt = fakeStt({ text: "x", raw_language: null, confidence: 0 });
  const res = await sttHandle(post({ ...fixture("stt.request.hindi"), audio_b64: "not base64!" }), await deps({ stt }));
  assertStringIncludes(await assertError(res, 400, "bad_request"), "base64");
  assertEquals(stt.calls.length, 0);
});

Deno.test("decodeAudio allows 1,500,000 decoded bytes and refuses more as audio_too_large", () => {
  assertEquals(decodeAudio(btoa("\0".repeat(LIMITS.sttAudioMaxBytes))).length, LIMITS.sttAudioMaxBytes);
  const err = assertThrows(() => decodeAudio(btoa("\0".repeat(LIMITS.sttAudioMaxBytes + 1))), HttpError);
  assertEquals([err.status, err.code, err.message], [400, "bad_request", "audio_too_large"]);
});

Deno.test("stt answers 502 provider_error when the provider fails", async () => {
  const stt: Stt = { transcribe: () => Promise.reject(new ProviderError("elevenlabs", 503, "busy")) };
  const d = await deps({ stt });
  await assertError(await quietly(() => sttHandle(post(fixture("stt.request.hindi")), d)), 502, "provider_error");
});

Deno.test("a provider that cannot be built fails only the request, as a JSON 500", async () => {
  const d = await deps();
  Object.defineProperty(d, "stt", {
    get: () => {
      throw new Error("ELEVENLABS_API_KEY is not set");
    },
  });
  Object.defineProperty(d, "tts", {
    get: () => {
      throw new Error("ELEVENLABS_VOICE_ID is not set");
    },
  });
  await assertError(await quietly(() => sttHandle(post(fixture("stt.request.hindi")), d)), 500, "internal");
  const cache = new LruCache<TtsResponse>(TTS_CACHE_ENTRIES);
  await assertError(await quietly(() => ttsHandle(post(fixture("tts.request.tamil")), d, cache)), 500, "internal");
});

// ---------------------------------------------------------------------------------------------
// /tts, further

Deno.test("tts answers the contract's response", async () => {
  const tts = fakeTts();
  const res = await ttsHandle(post(fixture("tts.request.tamil")), await deps({ tts }), new LruCache(TTS_CACHE_ENTRIES));
  const body = await res.json();
  assertEquals(contractErrors("tts", "response", body), []);
  assertEquals(body, { audio_b64: btoa(String.fromCharCode(...MP3)), mime: "audio/mpeg", provider: "elevenlabs" });
  const { text, language, speed } = fixture("tts.request.tamil");
  assertEquals(tts.calls, [{ text, lang: language, speed }]);
});

Deno.test("tts requires a device token and a valid request", async () => {
  const tts = fakeTts();
  const d = await deps({ tts });
  const cache = new LruCache<TtsResponse>(TTS_CACHE_ENTRIES);
  await assertError(await ttsHandle(post(fixture("tts.request.tamil"), {}), d, cache), 401, "unauthorized");
  for (const bad of [{ speed: 2 }, { speed: 0.5 }, { language: "ur" }, { text: "" }, { text: "x".repeat(601) }]) {
    const res = await ttsHandle(post({ ...fixture("tts.request.tamil"), ...bad }), d, cache);
    await assertError(res, 400, "bad_request");
  }
  assertEquals(tts.calls.length, 0);
});

Deno.test("tts cache keys on provider, model, voice, language, speed and text", async () => {
  const cache = new LruCache<TtsResponse>(TTS_CACHE_ENTRIES);
  const tts = fakeTts();
  const d = await deps({ tts });
  const base = fixture("tts.request.tamil");
  for (const body of [base, { ...base, speed: 1 }, { ...base, language: "hi" }, { ...base, text: "வணக்கம்" }, base]) {
    assertEquals((await ttsHandle(post(body), d, cache)).status, 200);
  }
  assertEquals(tts.calls.length, 4);
  for (const over of [{ voice: "another-voice" }, { model: "eleven_v3" }, { provider: "sarvam" as const }]) {
    const other = fakeTts(over);
    assertEquals((await ttsHandle(post(base), await deps({ tts: other }), cache)).status, 200);
    assertEquals(other.calls.length, 1, JSON.stringify(over));
  }
});

Deno.test("tts does not cache a provider failure", async () => {
  let calls = 0;
  const tts: Tts = {
    synthesize: () =>
      ++calls === 1
        ? Promise.reject(new ProviderError("elevenlabs", 503, "busy"))
        : Promise.resolve({ audio: MP3, mime: "audio/mpeg" }),
  };
  const d = await deps({ tts });
  const cache = new LruCache<TtsResponse>(TTS_CACHE_ENTRIES);
  await assertError(
    await quietly(() => ttsHandle(post(fixture("tts.request.tamil")), d, cache)),
    502,
    "provider_error",
  );
  assertEquals((await ttsHandle(post(fixture("tts.request.tamil")), d, cache)).status, 200);
  assertEquals(calls, 2);
});

Deno.test("the tts cache keeps the most recently used entries, 200 in the handler", () => {
  assertEquals([TTS_CACHE_ENTRIES, ttsCache.capacity], [200, 200]);
  const cache = new LruCache<number>(2);
  cache.set("a", 1);
  cache.set("b", 2);
  assertEquals(cache.get("a"), 1); // "a" is now the most recently used
  cache.set("c", 3); // so "b" goes
  assertEquals([cache.get("a"), cache.get("b"), cache.get("c"), cache.size], [1, undefined, 3, 2]);
  cache.clear();
  assertEquals(cache.size, 0);
});

// ---------------------------------------------------------------------------------------------
// The ElevenLabs adapters (field names checked against the API reference on 2026-11-28)

Deno.test("elevenlabs stt posts the clip and model to Scribe and reads text, language and probability", async () => {
  const f = mockFetch({ text: " नमस्ते ", language_code: "hin", language_probability: 0.97, words: [] });
  const result = await new ElevenLabsStt("k", "scribe_v2", f).transcribe(wavBytes(), "audio/wav", "hi");
  assertEquals(result, { text: "नमस्ते", raw_language: "hin", confidence: 0.97 });
  assertEquals(f.calls.length, 1);
  assertEquals([f.lastUrl(), f.calls[0].init.method], ["https://api.elevenlabs.io/v1/speech-to-text", "POST"]);
  const form = f.lastForm();
  assertEquals([form.get("model_id"), form.get("language_code")], ["scribe_v2", "hi"]);
  const file = form.get("file");
  assertInstanceOf(file, File);
  assertEquals(file.type, "audio/wav");
  assertEquals(new Uint8Array(await file.arrayBuffer()), wavBytes());
});

Deno.test("elevenlabs stt turns a missing language into null and keeps the confidence within 0 to 1", async () => {
  const cases: [Record<string, unknown>, SttResult][] = [
    [{ text: "", language_code: null, language_probability: null }, { text: "", raw_language: null, confidence: 0 }],
    [{ text: "ok", language_code: "", language_probability: 1.4 }, { text: "ok", raw_language: null, confidence: 1 }],
    [{ text: "ok", language_code: "eng", language_probability: -0.1 }, {
      text: "ok",
      raw_language: "eng",
      confidence: 0,
    }],
    [{ text: "ok" }, { text: "ok", raw_language: null, confidence: 0 }],
  ];
  for (const [reply, want] of cases) {
    const got = await new ElevenLabsStt("k", "scribe_v2", mockFetch(reply)).transcribe(wavBytes(), "audio/wav", null);
    assertEquals(got, want, JSON.stringify(reply));
  }
});

Deno.test("elevenlabs stt turns every failure into a ProviderError", async () => {
  const transcribe = (f: typeof fetch) =>
    new ElevenLabsStt("k", "scribe_v2", f).transcribe(wavBytes(), "audio/wav", null);
  const denied = await assertRejects(
    () => transcribe(mockFetch({ detail: { status: "invalid_api_key", message: "Invalid API key" } }, 401)),
    ProviderError,
  );
  assertEquals([denied.provider, denied.status], ["elevenlabs", 401]);
  assertStringIncludes(denied.message, "Invalid API key");
  const busy = await assertRejects(
    () => transcribe(mockFetch({ detail: { status: "system_busy" } }, 429)),
    ProviderError,
  );
  assertEquals(busy.status, 429);
  const offline = await assertRejects(() => transcribe(mockFetch(new TypeError("dns error"))), ProviderError);
  assertEquals(offline.status, 0);
  const odd = await assertRejects(() => transcribe(mockFetch({ detail: "no transcript" })), ProviderError);
  assertStringIncludes(odd.message, "text");
});

Deno.test("elevenlabs tts posts the card's request and returns the MP3", async () => {
  const f = mockFetch(MP3);
  const tts = new ElevenLabsTts("k", "eleven_v4_turbo", "voice-x", f);
  assertEquals([tts.provider, tts.model, tts.voice], ["elevenlabs", "eleven_v4_turbo", "voice-x"]);
  assertEquals(await tts.synthesize("नमस्ते", "hi", 0.85), { audio: MP3, mime: "audio/mpeg" });
  assertEquals(f.lastUrl(), "https://api.elevenlabs.io/v1/text-to-speech/voice-x?output_format=mp3_44100_64");
  assertEquals(f.calls[0].init.method, "POST");
  assertEquals([f.lastHeaders().get("xi-api-key"), f.lastHeaders().get("content-type")], ["k", "application/json"]);
  assertEquals(f.lastJson(), {
    text: "नमस्ते",
    model_id: "eleven_v4_turbo",
    voice_settings: { stability: 0.5, similarity_boost: 0.75, speed: 0.85 },
    language_code: "hi",
  });
});

Deno.test("elevenlabs tts sends language_code to v3 and v4, and omits unsupported v3 voice settings", async () => {
  const models: [string, boolean][] = [
    ["eleven_v4_turbo", true],
    ["eleven_v4", true],
    ["eleven_v3", true],
    ["eleven_multilingual_v2", false],
  ];
  for (const [model, sent] of models) {
    const f = mockFetch(MP3);
    await new ElevenLabsTts("k", model, "v", f).synthesize("vanakkam", "ta", 1);
    assertEquals(f.lastJson().language_code, sent ? "ta" : undefined, model);
    if (model === "eleven_v3") assertEquals(f.lastJson().voice_settings, { stability: 0.5 });
  }
});

Deno.test("elevenlabs tts turns every failure into a ProviderError", async () => {
  const synthesize = (f: typeof fetch) => new ElevenLabsTts("k", "eleven_v4_turbo", "v", f).synthesize("x", "hi", 0.85);
  const invalid = await assertRejects(
    () =>
      synthesize(
        mockFetch({ detail: [{ loc: ["body", "model_id"], msg: "unknown model", type: "value_error" }] }, 422),
      ),
    ProviderError,
  );
  assertEquals([invalid.provider, invalid.status], ["elevenlabs", 422]);
  assertStringIncludes(invalid.message, "unknown model");
  const offline = await assertRejects(() => synthesize(mockFetch(new TypeError("connection reset"))), ProviderError);
  assertEquals(offline.status, 0);
  const silent = await assertRejects(() => synthesize(mockFetch(new Uint8Array(0))), ProviderError);
  assertStringIncludes(silent.message, "audio");
});

// ---------------------------------------------------------------------------------------------
// sttFromEnv and ttsFromEnv

Deno.test("sttFromEnv builds ElevenLabs Scribe, scribe_v2 unless ELEVENLABS_STT_MODEL says otherwise", () => {
  const stt = sttFromEnv(envFrom({ ELEVENLABS_API_KEY: "k" }));
  assertInstanceOf(stt, ElevenLabsStt);
  assertEquals([stt.provider, stt.model], ["elevenlabs", "scribe_v2"]);
  const v3 = sttFromEnv(
    envFrom({ ELEVENLABS_API_KEY: "k", STT_PROVIDER: "elevenlabs", ELEVENLABS_STT_MODEL: "scribe_v3" }),
  );
  assertInstanceOf(v3, ElevenLabsStt);
  assertEquals(v3.model, "scribe_v3");
});

Deno.test("sttFromEnv refuses a missing key and an unknown provider", () => {
  assertThrows(() => sttFromEnv(envFrom({})), Error, "ELEVENLABS_API_KEY");
  assertThrows(() => sttFromEnv(envFrom({ ELEVENLABS_API_KEY: "k", STT_PROVIDER: "whisper" })), Error, "STT_PROVIDER");
});

Deno.test("ttsFromEnv builds ElevenLabs eleven_v4_turbo with the configured voice", () => {
  const tts = ttsFromEnv(envFrom({ ELEVENLABS_API_KEY: "k", ELEVENLABS_VOICE_ID: "voice-x" }));
  assertInstanceOf(tts, ElevenLabsTts);
  assertEquals([tts.provider, tts.model, tts.voice], ["elevenlabs", "eleven_v4_turbo", "voice-x"]);
  const v3 = ttsFromEnv(
    envFrom({
      ELEVENLABS_API_KEY: "k",
      ELEVENLABS_VOICE_ID: "voice-x",
      TTS_PROVIDER: "elevenlabs",
      ELEVENLABS_TTS_MODEL: "eleven_v3",
    }),
  );
  assertInstanceOf(v3, ElevenLabsTts);
  assertEquals(v3.model, "eleven_v3");
});

Deno.test("ttsFromEnv refuses a missing key or voice, an unknown provider and a Flash model", () => {
  const ok = { ELEVENLABS_API_KEY: "k", ELEVENLABS_VOICE_ID: "voice-x" };
  assertThrows(() => ttsFromEnv(envFrom({ ELEVENLABS_VOICE_ID: "voice-x" })), Error, "ELEVENLABS_API_KEY");
  assertThrows(() => ttsFromEnv(envFrom({ ELEVENLABS_API_KEY: "k" })), Error, "ELEVENLABS_VOICE_ID");
  assertThrows(() => ttsFromEnv(envFrom({ ...ok, TTS_PROVIDER: "polly" })), Error, "TTS_PROVIDER");
  assertThrows(() => ttsFromEnv(envFrom({ ...ok, ELEVENLABS_TTS_MODEL: "eleven_flash_v2_5" })), Error, "Flash");
});
