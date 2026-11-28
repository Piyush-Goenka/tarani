---
id: CH-14
title: Speech output, language policy, yes/no parser
status: in_progress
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
- [ ] 1. Write the failing `LanguagePolicyTest`:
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
- [ ] 2. Write the failing `ScriptDetectorTest`: one sentence per script maps to its `Script`, and `"123 !!"` maps to OTHER.
- [ ] 3. Write the failing `YesNoParserTest`:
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
- [ ] 4. Write the failing `CloudSpeechOutputTest`:
  - `requestsSpeed085AndLanguage`: the recorded request is `TtsRequest(text, "ta", 0.85)`.
  - `fallsBackToAndroidTtsOnBackendError`: the fallback is asked to speak the same text in the same language.
  - `longTextIsSplitAtSentenceEnds`: 700 characters of `।`-terminated sentences become two requests, each at most 600 characters.
- [ ] 5. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.voice.lang.*' --tests 'com.cohelper.voice.output.*'`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
- [ ] 6. Fill in `VoiceOutputModule`. Its "Speak samples" debug action speaks one sentence each in Hindi, Tamil and Bengali, first through the cloud voice and then through the fallback.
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
