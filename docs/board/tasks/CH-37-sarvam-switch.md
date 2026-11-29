---
id: CH-37
title: Sarvam speech switch
status: in_review
priority: P2
lane: backend
suggested_owner: teammate-b
owner: agent:codex
estimate: S
depends_on: [CH-31]
owns_paths: [supabase/functions/_shared/stt_sarvam.ts, supabase/functions/_shared/tts_sarvam.ts, supabase/functions/_shared/stt.ts, supabase/functions/_shared/tts.ts, supabase/functions/_shared/tests/sarvam_test.ts]
---

# CH-37: Sarvam speech switch

**Goal:** Let the server switch speech recognition or the voice to Sarvam with one environment variable. Sarvam has the best measured accuracy for Tamil, Telugu and Bengali. Nothing changes on the phone.

**Read first:** plan › Global Constraints (Speech defaults), Backend shapes (`Stt`, `Tts`); spec › the Sarvam paragraph. Check the current Sarvam API reference (docs.sarvam.ai) for every field below before coding, and log any difference.

**Files**
- Create: `supabase/functions/_shared/stt_sarvam.ts`, `supabase/functions/_shared/tts_sarvam.ts`
- Modify: `supabase/functions/_shared/stt.ts` and `tts.ts` (`*FromEnv` honours `STT_PROVIDER=sarvam` and `TTS_PROVIDER=sarvam`)
- Test: `supabase/functions/_shared/tests/sarvam_test.ts`

**Interfaces**
- Produces:
  - `class SarvamStt implements Stt`:
    - `POST https://api.sarvam.ai/speech-to-text`, with the header `api-subscription-key` and a multipart form: `file`, `model=saaras:v4`, `language_code=unknown`, `mode=codemix`.
    - The reply's `transcript` and `language_code` become `{ text, raw_language, confidence: language_code ? 0.8 : 0 }`. Sarvam returns no probability, so 0.8 is a documented constant.
  - `class SarvamTts implements Tts`:
    - `POST https://api.sarvam.ai/text-to-speech`, with `{ text, target_language_code: "<lang>-IN", model: "bulbul:v4-flash", pace: speed }`.
    - `or` maps to `od-IN`, and `en` maps to `en-IN`.
    - The reply's `audios[0]` (base64 WAV) becomes `{ audio, mime: "audio/wav" }`.

**Steps**
- [ ] 1. Write the failing tests (mocked fetch):
  - `sendsUnknownLanguageAndCodemix`
  - `mapsOdiaToOdIN`
  - `parsesTranscriptAndLanguage`
  - `fromEnvPicksSarvam`
- [ ] 2. Run `cd supabase/functions && deno task test`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
- [ ] 3. Set `SARVAM_API_KEY`, then redeploy `stt` and `tts` with `STT_PROVIDER=sarvam`. Compare one Tamil clip against ElevenLabs and record the result in the Log.
- [ ] 4. Ask the human to approve the commit `feat(backend): sarvam speech switch`.

**Done when**
- The tests pass.
- Switching `STT_PROVIDER` changes the provider with no app change.

## Log
- 2026-11-29 23:33 status -> in_review: Sarvam STT and TTS switches implemented and covered by mock provider tests. Current vendor API uses language_code for TTS and supplies optional language_probability for STT. Provider audio comparison waits on credentials.
