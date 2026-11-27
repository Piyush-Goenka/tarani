---
id: CH-53
title: Multilingual end to end and phrase tables
status: todo
priority: P0
lane: integration
suggested_owner: teammate-b
owner: none
estimate: M
depends_on: [CH-50]
owns_paths: [android/app/src/main/java/com/cohelper/core/i18n/, android/app/src/test/java/com/cohelper/core/PhrasesTest.kt, supabase/functions/_shared/phrases.ts, docs/research/language-check.md]
---

# CH-53: Multilingual end to end and phrase tables

**Goal:** Deliver on the team's decision that Co-helper replies in whatever language it hears.
- Fill every fixed phrase in all 11 reply languages, on both the phone and the server.
- Prove on a real phone that the same request in Hindi, Tamil and Bengali gets its reply in that language.
- Prove that one-word answers never flip the language.
- Check that Wispr Flow dictation works in the text box.

**Read first:** plan › Global Constraints (Language, Reply languages), Review Focus 1; spec › "Replying in whatever language the parent speaks".

**Files**
- Modify: `android/.../core/i18n/PhraseTable.kt` (bn, ta, te, mr, gu, kn, ml, pa, or)
- Modify: `android/.../core/PhrasesTest.kt` (add `everyLanguageCoversEveryKey`)
- Modify: `supabase/functions/_shared/phrases.ts` (all 11 languages)
- Create: `docs/research/language-check.md`

**Steps**
- [ ] 1. Write the failing test `everyLanguageCoversEveryKey`: every `PhraseKey` has non-blank text in all 11 `Lang` values, the `{0}`-style placeholders match the English entry, and no text contains an em dash. Add the same check to the server phrase table, as a `phrases_test.ts`.
- [ ] 2. Draft the nine missing languages, in native script and polite register, keeping the strings short enough to speak in under 5 seconds. Agents may draft them. Every drafted row goes into `language-check.md` with a "needs native review" column. A teammate or a family member reviews at least Tamil and Bengali before the demo.
- [ ] 3. Run `./gradlew :app:testDebugUnitTest --tests 'com.cohelper.core.*'` and `deno task test`. Expected: PASS.
- [ ] 4. On phone 1, say the ride request in Hindi, then Tamil ("கோவிலுக்கு ஆட்டோ வேண்டும்"), then Bengali ("মন্দিরে যাওয়ার জন্য অটো ডাকো"), then English. Expected: each read-back and every later prompt comes in that same language.
- [ ] 5. Language-lock drill: during a Tamil task, answer the confirmation with "ok". Expected: the second confirmation is still in Tamil.
- [ ] 6. Typed path: type "mujhe dawai yaad dilao" in the home text box. Expected: the reply is in Hindi.
- [ ] 7. Wispr Flow (moved here from CH-04):
  1. With Flow installed and its accessibility on, check that the Flow bubble inserts text into the home text box.
  2. Check that Co-helper's own service still reads Uber screens while Flow is on.

  Record any conflict in the Log.
- [ ] 8. Record misheard words per language in `language-check.md`. Then ask the human to approve the commit `feat(i18n): phrases in all 11 languages`.

**Done when**
- `everyLanguageCoversEveryKey` passes on the phone and the server.
- The 4-language run and the lock drill pass on a real phone.
- The Flow results are recorded.

## Log
