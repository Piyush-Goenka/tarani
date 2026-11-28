---
id: CH-31
title: Speech endpoints with ElevenLabs
status: done
priority: P0
lane: backend
suggested_owner: teammate-b
owner: agent:claude-s2-ch-31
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
- [x] 1. Write the failing `speech_test.ts`, with fake `Stt` and `Tts` in the deps and a mocked `fetchFn` for the adapter tests:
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
- [x] 2. Run `cd supabase/functions && deno task test`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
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
- 2026-11-28 05:15 claimed by agent:claude-s2-ch-31 (forced)
- 2026-11-28 05:15 force-start approved by the human 2026-11-28 to run in parallel with CH-03; edits to the CH-03 stubs stt.ts and tts.ts replace only sttFromEnv and ttsFromEnv and keep every export
- 2026-11-28 05:22 work moved to worktree .worktrees/ch-31-speech-endpoints on branch ch-31-speech-endpoints-elevenlabs (from main bb7fc1b) per the coordinator; nothing had been written in ROOT yet; baseline deno task test in the worktree 69 passed, 0 failed
- 2026-11-28 05:29 API check 2026-11-28, speech-to-text (ElevenLabs API reference speech-to-text/convert and the models page): verified POST https://api.elevenlabs.io/v1/speech-to-text, the xi-api-key header, multipart model_id (required) and file, optional language_code (ISO 639-1 or 639-3; unset means auto-detect), and the reply's text, language_code and language_probability (all required in the single-channel reply). Difference: scribe_v2 is now the previous model and the models page names scribe_v3 the current recommendation for recorded audio (scribe_v1 is deprecated). Kept the card's default scribe_v2 (plan, .env.example); ELEVENLABS_STT_MODEL=scribe_v3 switches it with no code change. The docs disagree on the reply's code form (examples hi-style, description hin-style); normalizeLanguage maps both
- 2026-11-28 05:29 API check 2026-11-28, text-to-speech (text-to-speech/convert reference, models page, Eleven v4 page, changelog 2026-09-28, help center): verified POST /v1/text-to-speech/{voice_id}, xi-api-key, output_format mp3_44100_64 (allowed; the default is mp3_44100_128), body text, model_id and voice_settings with stability (default 0.5), similarity_boost (default 0.75) and speed (default 1; the help center gives 0.7 to 1.2, so 0.85 is in range). eleven_v4_turbo exists and covers all 11 reply languages; Flash v2.5 covers only hi and ta of them, so the card's reason for refusing Flash holds
- 2026-11-28 05:29 UNVERIFIED, for the live check in step 3: (a) the docs offer eleven_v4_turbo only through the Text to Dialogue WebSocket (wss://api.elevenlabs.io/v1/text-to-dialogue/stream-input) and never say whether POST /v1/text-to-speech accepts it; (b) the Eleven v4 page says Style and Speed sliders are not available in Eleven v4, so speed 0.85 may be ignored or refused with v4 Turbo. Coded as the card says (REST endpoint, speed sent); the model comes from ELEVENLABS_TTS_MODEL, so it can change at deploy. If either fails live, the human picks: slow playback on the phone, a model with speed control, or a Text to Dialogue WebSocket adapter (new card)
- 2026-11-28 05:29 language_code for TTS: the reference defines it as language enforcement (ISO 639-1; models that do not support the code ignore it; multilingual_v2 does not support it), and the Eleven v4 page documents it for the v4 family with ISO 639-1 codes for all 11 reply languages, so the adapter sends language_code only for eleven_v4* models
- 2026-11-28 05:38 implementation decisions: (1) additive interface change in stt.ts and tts.ts: an optional readonly provider on Stt and Tts, plus model and voice on Tts. The handlers report the provider and key the tts cache on model and voice without hard-coding ElevenLabs, so CH-37's Sarvam classes only set these fields and never edit the handlers. Every CH-03 export and signature is kept (UnwiredStt and UnwiredTts stay, with neutral messages; CH-32's tests use them). (2) tts handle takes an optional third argument, the LruCache (default: the exported module-scope ttsCache of 200 entries), so tests inject a fresh cache. (3) tts_elevenlabs.ts reuses elevenLabsFetch exported from stt_elevenlabs.ts, because no new shared file is allowed outside owns_paths. (4) The card's consumed names match the real CH-03 exports; nothing renamed
- 2026-11-28 05:38 behavior details: an ElevenLabs non-2xx becomes a ProviderError with ElevenLabs' status and the first 300 characters of its body (429 answers rate_limited, anything else 502 provider_error); no response becomes ProviderError status 0 (502); a reply without text or with empty audio is a ProviderError. The STT adapter trims the text, maps an empty language_code to null and clamps language_probability to 0..1. The stt.request schema caps audio_b64 at 2,000,000 characters (exactly 1,500,000 bytes), so oversized clips get the schema's own 400 first; decodeAudio's byte-exact audio_too_large check is unit-tested directly. An unknown STT_PROVIDER or TTS_PROVIDER (sarvam too, until CH-37), a missing key or voice, or a Flash model throws in the factory, which deps.ts turns into a JSON 500 for that request only. Formatted with deno fmt --line-width 120, like CH-03
- 2026-11-28 05:38 verified: speech_test.ts 29 passed, 0 failed (the card's 7 plus 22 on contract shapes, auth and validation, cache key fields, failures not cached, LRU order, the adapters' wire format, error mapping and the env factories); five mutations (cache read removed, language_code always sent, speed dropped, Flash check off, size check off) each fail at least one test; deno task test in the worktree 98 passed, 0 failed; main 105ad72 plus this branch's files 175 passed, 0 failed; deno check of stt/index.ts and tts/index.ts and deno lint clean. No network call, key or deploy was used. Step 3 (voice choice, secrets, deploy, Hindi and Tamil clips) is left unticked for the human
- 2026-11-28 05:39 status -> in_review: branch ch-31-speech-endpoints-elevenlabs (worktree .worktrees/ch-31-speech-endpoints, based on main bb7fc1b): 9 files staged, not committed, for the coordinator to commit as feat(backend): stt and tts endpoints with elevenlabs. speech_test.ts 29/29, worktree deno task test 98/98, main 105ad72 plus this branch 175/175, index.ts files type-check, lint clean. Voice choice, secrets, deploy and live Hindi and Tamil clips wait for the human: needs ELEVENLABS_API_KEY, a voice id and a linked Supabase project. Open: eleven_v4_turbo on the REST text-to-speech endpoint and its speed support are unverified in the docs (see Log)
- 2026-11-28 05:41 status -> done: merged into main: commit ef975a0, merge 23240e7; main backend 234/234. Voice choice, secrets, deploy and the Hindi and Tamil clips move to CH-38 step 4
- 2026-11-28 05:44 merged branch ch-31-speech-endpoints-elevenlabs and worktree .worktrees/ch-31-speech-endpoints deleted on the human's instruction (card done, branch already in main, worktree clean and unused); by lead agent:claude-lead-2
