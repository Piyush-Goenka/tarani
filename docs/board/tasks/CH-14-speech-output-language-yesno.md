---
id: CH-14
title: Speech output, language policy, yes/no parser
status: done
priority: P0
lane: android-voice
suggested_owner: teammate-b
owner: agent:claude-s2-ch-14
estimate: M
depends_on: [CH-02]
owns_paths: [android/app/src/main/java/com/cohelper/voice/output/, android/app/src/main/java/com/cohelper/voice/lang/, android/app/src/main/java/com/cohelper/voice/VoiceOutputModule.kt, android/app/src/test/java/com/cohelper/voice/output/, android/app/src/test/java/com/cohelper/voice/lang/]
---

# CH-14: Speech output, language policy, yes/no parser

**Goal:** Speak to the parent in the right language and at a slower pace, decide which language to reply in, and understand yes, no, stop and "misheard" in every supported language.

**Read first:** plan › Global Constraints (Language, Speech defaults), Review Focus 1, Contracts v1 › `/tts`, Android ports. Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Create in `voice/output/`: `AudioPlayer.kt` (including `MediaPlayerAudioPlayer`), `CloudSpeechOutput.kt`, `AndroidTtsOutput.kt`
- Create in `voice/lang/`: `LanguagePolicy.kt`, `ScriptDetector.kt`, `YesNoParser.kt`
- Modify: `voice/VoiceOutputModule.kt`
- Test: `voice/lang/LanguagePolicyTest.kt`, `voice/lang/ScriptDetectorTest.kt`, `voice/lang/YesNoParserTest.kt`, `voice/output/CloudSpeechOutputTest.kt`

**Interfaces**
- Consumes: `BackendClient`, `TtsRequest`, `SpeechOutput`, `Heard`, `Lang`, `YesNo` (CH-02).
- Produces:
  - **Playback:**
    - `interface AudioPlayer { suspend fun play(bytes: ByteArray, mime: String); fun stop() }`. `MediaPlayerAudioPlayer` writes the audio to a cache file, plays it, and suspends until it finishes.
  - **Cloud speech:** `class CloudSpeechOutput(backend: BackendClient, player: AudioPlayer, fallback: SpeechOutput, speed: Double = 0.85) : SpeechOutput`.
    - It sends `TtsRequest(text, lang.code, speed)` and plays the result.
    - Failure or empty audio falls back to `fallback.speak(text, lang)`.
    - Text over 600 characters is split at sentence ends (`।`, `.`, `?`, `!`) and spoken in order.
  - **Offline speech:** `class AndroidTtsOutput(context: Context) : SpeechOutput`.
    - Locales: hi-IN, en-IN, bn-IN, ta-IN, te-IN, mr-IN, gu-IN, kn-IN, ml-IN, pa-IN, or-IN.
    - `setSpeechRate(0.85f)`, and en-IN when the phone lacks the voice.
  - **Script detection:** `enum class Script { DEVANAGARI, BENGALI, GURMUKHI, GUJARATI, ORIYA, TAMIL, TELUGU, KANNADA, MALAYALAM, LATIN, OTHER }` and `object ScriptDetector { fun dominant(text: String): Script }`. It counts letters per Unicode block; OTHER means no letters.
  - **Language policy:** `object LanguagePolicy { const val MIN_CONFIDENCE = 0.6f; const val SAME_SCRIPT_OVERRIDE = 0.85f; fun decide(detected: Lang?, confidence: Float, text: String, locked: Lang?, home: Lang): Lang }`. Rules, in order:
    1. If `locked` is set, return it.
    2. If `detected` is set and `confidence >= 0.6`: when `detected` and `home` are both in {HI, MR}, differ, and `confidence < 0.85`, return `home`. Otherwise return `detected`.
    3. Otherwise go by script:
       - DEVANAGARI: `home` if `home` is HI or MR, otherwise HI.
       - BENGALI → BN, GURMUKHI → PA, GUJARATI → GU, ORIYA → OR.
       - TAMIL → TA, TELUGU → TE, KANNADA → KN, MALAYALAM → ML.
    4. LATIN: return HI when the text has at least one strong Hinglish word, or two weak ones; otherwise EN.
       - Strong: hai, hain, kya, karo, mujhe, chahiye, nahi, nahin, kijiye, bula, bulao, mangwa, dikhao, dawai.
       - Weak: ka, ki, ke, se, ko, do, aur, ji.
    5. Otherwise return `home`.
  - **Yes/no parsing:** `object YesNoParser { fun parse(text: String, lang: Lang): YesNo? }`.
    - It lowercases, strips punctuation, and matches whole words or phrases, never substrings.
    - The order is STOP, then MISHEARD, then the yes/no check.
    - When YES and NO words both appear, it returns null.
    - The word lists cover every supported language in its native script, plus common Latin forms. Implementers may add words but not remove these:
      - **STOP:** ruko, rukiye, roko, stop, band karo, bas karo, रुको, रुकिए, நிறுத்து, থামো, ఆపు, थांबा, થોભો, ನಿಲ್ಲಿಸು, നിർത്തൂ, ਰੁਕੋ, ରୁହ
      - **MISHEARD:** galat, galat suna, wrong, गलत
      - **NO:** nahi, nahin, na, mat, no, nope, नहीं, ना, இல்லை, வேண்டாம், না, లేదు, వద్దు, नाही, नको, ના, ಇಲ್ಲ, ಬೇಡ, ഇല്ല, വേണ്ട, ਨਹੀਂ, ନା
      - **YES:** haan, han, ha, haa, ji, theek hai, thik hai, kar do, karo, ok, okay, yes, sahi, bilkul, हाँ, हां, जी, ठीक है, ஆமா, ஆம், சரி, হ্যাঁ, ঠিক আছে, అవును, సరే, हो, होय, હા, ಹೌದು, ಸರಿ, അതെ, ശരി, ਹਾਂ, ਜੀ, ହଁ, ହଉ
  - **`VoiceOutputModule` exposes:**
    - `speechOutput` (cloud, with the Android voice as fallback)
    - `languageDecider: (Heard, Lang?, Lang) -> Lang`, an adapter over `LanguagePolicy.decide`
    - `yesNoParser: (String, Lang) -> YesNo?`
    - The debug action "Speak samples"

**Steps**
- [x] 1. Write the failing `LanguagePolicyTest`:
```kotlin
@Test fun lockedLanguageWinsOverConfidentDetection() = assertEquals(Lang.HI, LanguagePolicy.decide(Lang.EN, 0.97f, "ok", locked = Lang.HI, home = Lang.HI))
@Test fun confidentDetectionUsedWhenUnlocked() = assertEquals(Lang.TA, LanguagePolicy.decide(Lang.TA, 0.9f, "எனக்கு ஆட்டோ வேண்டும்", null, Lang.HI))
@Test fun lowConfidenceFallsBackToScript() = assertEquals(Lang.TA, LanguagePolicy.decide(Lang.EN, 0.4f, "மருந்து வேண்டும்", null, Lang.HI))
@Test fun sameScriptTieGoesToHome() {
  assertEquals(Lang.HI, LanguagePolicy.decide(Lang.MR, 0.7f, "मला औषध हवे", null, Lang.HI))
  assertEquals(Lang.MR, LanguagePolicy.decide(Lang.MR, 0.9f, "मला औषध हवे", null, Lang.HI)) }
@Test fun latinHinglishGoesHindi() = assertEquals(Lang.HI, LanguagePolicy.decide(null, 0f, "mujhe auto chahiye", null, Lang.TA))
@Test fun latinEnglishGoesEnglish() = assertEquals(Lang.EN, LanguagePolicy.decide(null, 0f, "book a cab to the temple", null, Lang.HI))
@Test fun noLettersFallBackHome() = assertEquals(Lang.BN, LanguagePolicy.decide(null, 0f, "12345", null, Lang.BN))
```
- [x] 2. Write the failing `ScriptDetectorTest`: one sentence per script maps to its `Script`, and `"123 !!"` maps to OTHER.
- [x] 3. Write the failing `YesNoParserTest`:
```kotlin
@Test fun parsesAcrossLanguages() {
  assertEquals(YesNo.YES, YesNoParser.parse("haan ji", Lang.HI)); assertEquals(YesNo.NO, YesNoParser.parse("नहीं", Lang.HI))
  assertEquals(YesNo.STOP, YesNoParser.parse("ruko", Lang.HI)); assertEquals(YesNo.YES, YesNoParser.parse("ஆமா", Lang.TA))
  assertEquals(YesNo.NO, YesNoParser.parse("না", Lang.BN)); assertEquals(YesNo.MISHEARD, YesNoParser.parse("galat suna", Lang.HI))
  assertEquals(YesNo.STOP, YesNoParser.parse("nahi nahi ruko", Lang.HI))
}
@Test fun unclearIsNull() {
  assertNull(YesNoParser.parse("hmm", Lang.HI)); assertNull(YesNoParser.parse("haan nahi", Lang.HI))
  assertNull(YesNoParser.parse("mera naam Asha hai", Lang.HI))   // "na" inside "naam" must not match
}
```
- [x] 4. Write the failing `CloudSpeechOutputTest`:
  - `requestsSpeed085AndLanguage`: the recorded request is `TtsRequest(text, "ta", 0.85)`.
  - `fallsBackToAndroidTtsOnBackendError`: the fallback is asked to speak the same text in the same language.
  - `longTextIsSplitAtSentenceEnds`: 700 characters of `।`-terminated sentences become two requests, each at most 600 characters.
- [x] 5. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.voice.lang.*' --tests 'com.cohelper.voice.output.*'`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
- [x] 6. Fill in `VoiceOutputModule`. Its "Speak samples" debug action speaks one sentence each in Hindi, Tamil and Bengali, first through the cloud voice and then through the fallback.
- [ ] 7. Device check: the samples are audible and slower than the default pace. Record in the Log which languages have offline voices on each phone.
- [ ] 8. Ask the human to approve the commit `feat(voice): speech output, language policy, yes/no parser`.

**Done when**
- All four test classes pass, including `lockedLanguageWinsOverConfidentDetection`.
- The device check is recorded in the Log.

## Log
- 2026-11-28 05:37 from CH-32 (2026-11-28): the server's stop list now also has the Devanagari forms रोको, बंद करो and बस करो, because speech-to-text writes Hindi in Devanagari; add them to YesNoParser's STOP list so the phone and the server stop on the same words
- 2026-11-28 05:42 from CH-02: TtsRequest(text, lang, 0.85) takes the Lang enum, not lang.code. VoiceOutputModule.languageDecider and yesNoParser are pre-declared names to fill
- 2026-11-28 05:46 claimed by agent:claude-s2-ch-14
- 2026-11-28 05:46 works in worktree .worktrees/ch-14-speech-output on branch ch-14-speech-output-language-yesno (from main 9f2a2f3); device check left for the human
- 2026-11-28 05:47 machine note from lead agent:claude-lead-2: 8 Android cards are now in progress at once (CH-10, 13, 14, 15, 16, 23, 24, 25) on a 16 GB Intel Mac that already shows load 52 and 11.4 GB swap. Each Gradle build can take about 4 GB (android/gradle.properties). Keep Gradle runs short and serial within this card (--max-workers=2, --tests filters), and let other builds finish first when the machine is swapping. The Android lane is coordinated by agent:claude-lead
- 2026-11-28 05:49 machine overload (load average 52, swap 11.4 of 12 GB): run every Gradle command through the shared build-slot wrapper, which allows 2 builds machine-wide: /Users/piyushgoenka/Desktop/New-Plans/Hackathons/WhisprFlow/.tools/bin/gradle-slot ./gradlew --max-workers=2 <tasks>. Prefer --tests filters; run the full suite and lint once, at the end. Logged by agent:claude-lead
- 2026-11-28 06:07 red: the four test classes are written (LanguagePolicyTest, ScriptDetectorTest, YesNoParserTest, CloudSpeechOutputTest); the focused run fails to compile on unresolved LanguagePolicy, ScriptDetector, YesNoParser, CloudSpeechOutput, AudioPlayer, as expected
- 2026-11-28 06:11 green: focused run passes 42/42 (LanguagePolicyTest 16, ScriptDetectorTest 4, YesNoParserTest 11, CloudSpeechOutputTest 11); every word on the card is in YesNoParser, checked code point by code point
- 2026-11-28 06:13 names: TtsRequest takes the Lang enum, so requestsSpeed085AndLanguage expects TtsRequest(text, Lang.TA, 0.85) (the card says "ta") and checks it against the contract fixture tts.request.tamil. VoiceOutputModule keeps the pre-declared speechOutput, languageDecider, yesNoParser and debugActions; it adds a second debug action, Show offline voices, for step 7
- 2026-11-28 06:13 YesNoParser keeps every card word (a test checks each one) and adds: STOP रोको, बंद करो, बस करो (CH-32), band kar do, bas kar do, बंद कर दो, बस कर दो (they contain the yes phrase kar do, so without them they read as yes), rok do, रोक दो, ruk, रुक, रुकिये, wait, स्टॉप; MISHEARD ग़लत, misheard, and the word for wrong in the 9 other languages (drafted, needs native review); NO extra spellings, cancel, later, colloquial no, and negated yes words (mat karo, ji nahi, bilkul nahi, not ok, cancel kar do) that read as NO because a longer phrase claims its words first; YES only yeah, yep, ओके, ஆமாம், ठीक आहे, ਠੀਕ ਹੈ. The server precheck (CH-32) does not have the extra STOP words; it can copy them if wanted
- 2026-11-28 06:13 deviation for review: "हो" (from the card's YES list) counts as yes only when lang is MR. That is the parser's only use of lang: in Hindi हो is a form of to be, so "क्या हो रहा है" (what is happening) would otherwise confirm a ride. hoIsYesOnlyInMarathi pins it; say if it should count in every language
- 2026-11-28 06:13 LanguagePolicy and ScriptDetector: letters count per Unicode block, and Indic vowel signs and other marks count with their script, so code-mixed "मुझे Uber से auto चाहिए" stays Devanagari. Letters of an unsupported script count as OTHER, so Urdu gets home. A tie goes to the Indic script. Each Hinglish weak word counts once, so "what do I do" stays English
- 2026-11-28 06:13 CloudSpeechOutput additions: waits at most 6 s for /tts (CLOUD_TIMEOUT_MS), so a slow network falls back instead of stalling (Review Focus 3). Once a part fails, the phone's voice speaks the rest and the cloud is not asked again. stop() also drops parts not yet spoken. Calls speak one at a time, and lastFallbackReason feeds the debug screen. MediaPlayerAudioPlayer plays as speech on the media stream (the same stream as Android TTS), ducks other audio, and has a watchdog. AndroidTtsOutput starts its engine when it is built and falls back to en-IN. No file outside owns_paths changed
- 2026-11-28 06:13 step 7 is for the human (agents ran no adb). 1) cd android && ./gradlew :app:assembleDebug, then adb install -r app/build/outputs/apk/debug/app-debug.apk. 2) Open Co-helper and long-press the screen title to open Debug. 3) Tap "voice output: Show offline voices" and copy its lines (the engine, then one line per language: offline voice, may need the network, or no voice) into this Log for each phone. 4) Turn the media volume up and tap "voice output: Speak samples". You hear one sentence each in Hindi, Tamil and Bengali, first in the cloud voice and then in the phone's voice. Check that each is audible and slower than normal speech (rate 0.85; Android's default is 1.0). The result text says which voice spoke and which locale the phone used (en-IN when a voice is missing). 5) On this branch NetModule.backend is still the no-op client, so the cloud half reports "the phone's voice spoke instead (not_configured)" and you hear the phone's voice twice. To hear the cloud voice, CH-50 must wire CH-25's HTTP client, secrets.properties must be filled in, and /tts must be deployed (CH-31, CH-38)
- 2026-11-28 06:14 gradle: the red run (4 s), the focused green run (35 s) and the full assembleDebug plus testDebugUnitTest (21 s) ran as plain ./gradlew, one at a time and mostly from the build cache, before I saw the 05:47 and 05:49 slot-wrapper notes. lintDebug then ran once through gradle-slot with --max-workers=2: 0 issues, no NewApi. Full testDebugUnitTest 88/88 (46 scaffold + 42 CH-14)
- 2026-11-28 06:14 status -> in_review: branch ch-14-speech-output-language-yesno, staged (12 files); focused voice tests 42/42 (LanguagePolicyTest 16, ScriptDetectorTest 4, YesNoParserTest 11, CloudSpeechOutputTest 11); full testDebugUnitTest 88/88; assembleDebug ok; lintDebug 0 issues; device check waits for the human
- 2026-11-28 06:14 Review Focus 3 risk found by CH-25: when the network stalls (not drops), stt or agent-step can use its full 20 s budget, and then CloudSpeechOutput trying /tts for NETWORK_PROBLEM can add up to 15 s before the Android-voice fallback, about 35 s in total against the plan's 20 s. Fix here: after a BackendError("network"), speak NETWORK_PROBLEM straight through the local Android TextToSpeech (skip /tts), for example with a short circuit breaker. Logged by agent:claude-lead
- 2026-11-28 06:15 merged into main: commit 6800c95, merge 7efd7ff. Coordinator decision: 'हो' counts as yes only when the locked language is Marathi (in Hindi it appears in ordinary sentences, and a false yes is the dangerous error). Native review needed for the added 'wrong' words in 9 languages
- 2026-11-28 06:17 status -> done: merged: commit 6800c95, merge 7efd7ff; merged main builds and passes 290/290 unit tests. The server's /understand stop list now matches the phone's extra forms (merge 1bc038e). Device check (step 7: Show offline voices, Speak samples in Hindi, Tamil and Bengali) moves to CH-53, the multilingual end-to-end card. Native review needed for the 'wrong' words in 9 languages
