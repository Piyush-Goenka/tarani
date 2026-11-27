---
id: CH-31
title: Speech endpoints with ElevenLabs
status: todo
priority: P0
lane: backend
suggested_owner: teammate-b
owner: none
estimate: M
depends_on: [CH-03]
owns_paths: [supabase/functions/_shared/stt.ts, supabase/functions/_shared/tts.ts, supabase/functions/_shared/stt_elevenlabs.ts, supabase/functions/_shared/tts_elevenlabs.ts, supabase/functions/_shared/tests/speech_test.ts, supabase/functions/stt/, supabase/functions/tts/]
---

# CH-31: Speech endpoints with ElevenLabs

**Goal:** Two endpoints:
- `/stt` takes a WAV clip, lets ElevenLabs Scribe detect the language, and returns the text, our language code and a confidence.
- `/tts` turns text into speech with `eleven_v4_turbo` at the requested speed.

**Read first:** plan › Global Constraints (Speech defaults), Contracts v1 › `/stt` and `/tts`, Backend shapes; spec › "Sarvam recognises Indian languages best, and ElevenLabs is quickest to wire into Kotlin". Check the current ElevenLabs API reference for every field name below before coding, and record any difference in the Log.

**Files**
- Modify (replace the CH-03 stubs): `supabase/functions/_shared/stt.ts` (`sttFromEnv`), `supabase/functions/_shared/tts.ts` (`ttsFromEnv`)
- Create: `supabase/functions/_shared/stt_elevenlabs.ts`, `supabase/functions/_shared/tts_elevenlabs.ts`
- Create: `supabase/functions/stt/index.ts`, `supabase/functions/stt/handler.ts`, `supabase/functions/tts/index.ts`, `supabase/functions/tts/handler.ts`
- Test: `supabase/functions/_shared/tests/speech_test.ts`

**Interfaces**
- Consumes (CH-03): `Stt`, `Tts`, `Deps`, `readJson`, `requireDevice`, `errorResponse`, `json`, `normalizeLanguage`, `sha256Hex`, `MemoryRepo`.
- Produces:
```ts
export class ElevenLabsStt implements Stt { constructor(apiKey: string, model: string, fetchFn?: typeof fetch) }
export class ElevenLabsTts implements Tts { constructor(apiKey: string, model: string, voiceId: string, fetchFn?: typeof fetch) }
export function sttFromEnv(env?): Stt   // STT_PROVIDER "elevenlabs" (default); "sarvam" is added by CH-37
export function ttsFromEnv(env?): Tts   // TTS_PROVIDER "elevenlabs" (default); "sarvam" is added by CH-37
export async function handle(req: Request, deps: Deps): Promise<Response>   // in stt/handler.ts and tts/handler.ts
```
- **Speech-to-text:** `POST https://api.elevenlabs.io/v1/speech-to-text`.
  - The `xi-api-key` header, and a multipart form with `model_id` (`ELEVENLABS_STT_MODEL`, default `scribe_v2`) and `file` (the WAV).
  - `language_code` is sent **only** when `hint` is not null.
  - The response's `text`, `language_code` and `language_probability` become `{ text, raw_language: language_code ?? null, confidence: language_probability ?? 0 }`.
- **Text-to-speech:** `POST https://api.elevenlabs.io/v1/text-to-speech/${voiceId}?output_format=mp3_44100_64`.
  - The `xi-api-key` header, and the body `{ text, model_id, voice_settings: { stability: 0.5, similarity_boost: 0.75, speed } }`.
  - Add `language_code: lang` only if the model's docs list language enforcement for it.
  - It returns `{ audio, mime: "audio/mpeg" }`.
  - The constructor throws when `model` starts with `eleven_flash`, because Flash v2.5 covers only Hindi and Tamil.
- **The `stt` handler:**
  - It runs `requireDevice`, then `readJson(req, "stt", "request")`, then decodes the base64.
  - More than 1,500,000 bytes is `HttpError(400, "bad_request", "audio_too_large")`.
  - It returns `200 { text, language: normalizeLanguage(raw_language), raw_language, confidence, provider: "elevenlabs" }`.
- **The `tts` handler:**
  - It runs `requireDevice`, then `readJson(req, "tts", "request")`.
  - An in-memory LRU cache of 200 entries is keyed by `sha256Hex(provider|model|voice|lang|speed|text)`.
  - It returns `200 { audio_b64, mime, provider }`.
- **Errors** go through `errorResponse`. A provider failure is a 502 `provider_error`.

**Steps**
- [ ] 1. Write the failing `speech_test.ts`, with fake `Stt` and `Tts` in the deps and a mocked `fetchFn` for the adapter tests:
```ts
Deno.test("stt normalizes the provider language", async () => {
  const res = await sttHandle(post(fixture("stt.request.hindi"), { "x-device-token": "tok" }), deps({ stt: fakeStt({ text: "namaste", raw_language: "hin", confidence: 0.9 }) }));
  assertEquals((await res.json()).language, "hi"); });
Deno.test("stt rejects audio over 1.5 MB", ...);               // 400 bad_request
Deno.test("stt requires a device token", ...);                  // 401 unauthorized
Deno.test("elevenlabs stt sends no language when hint is null", async () => {
  const f = mockFetch({ text: "x", language_code: "hin", language_probability: 0.8 });
  await new ElevenLabsStt("k", "scribe_v2", f).transcribe(wavBytes(), "audio/wav", null);
  assertEquals(f.lastForm().has("language_code"), false); assertEquals(f.lastHeaders().get("xi-api-key"), "k"); });
Deno.test("tts refuses Flash models", () => assertThrows(() => new ElevenLabsTts("k", "eleven_flash_v2_5", "v")));
Deno.test("tts passes the requested speed", ...);              // voice_settings.speed === 0.85
Deno.test("tts cache hit skips the provider", ...);            // the same request twice -> the provider is called once
```
- [ ] 2. Run `cd supabase/functions && deno task test`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
- [ ] 3. With the human:
  1. Choose `ELEVENLABS_VOICE_ID`: a multilingual voice that sounds natural in Hindi and Tamil.
  2. Set the secrets (`supabase secrets set ELEVENLABS_API_KEY=... ELEVENLABS_VOICE_ID=... ELEVENLABS_STT_MODEL=... ELEVENLABS_TTS_MODEL=eleven_v4_turbo`).
  3. Deploy with `supabase functions deploy stt tts`.
  4. Call both with curl, using a test device token from CH-34's `/pair` or one seeded through the SQL editor.

  Record the latency and the detected language for one Hindi clip and one Tamil clip in the Log.
- [ ] 4. Ask the human to approve the commit `feat(backend): stt and tts endpoints with elevenlabs`.

**Done when**
- The speech tests pass.
- The deployed `/stt` returns `language: "hi"` for a Hindi clip, and `/tts` returns playable MP3.

## Log
