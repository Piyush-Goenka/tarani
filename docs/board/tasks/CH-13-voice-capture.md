---
id: CH-13
title: Voice capture and microphone session service
status: todo
priority: P0
lane: android-voice
suggested_owner: teammate-b
owner: none
estimate: M
depends_on: [CH-02]
owns_paths: [android/app/src/main/java/com/cohelper/voice/capture/, android/app/src/main/java/com/cohelper/voice/session/, android/app/src/main/java/com/cohelper/voice/VoiceCaptureModule.kt, android/app/src/test/java/com/cohelper/voice/capture/]
---

# CH-13: Voice capture and microphone session service

**Goal:** Record the parent's voice reliably as 16 kHz WAV, stopping on silence, even while another app is on screen, and turn it into `Heard` through `/stt`.

**Read first:** plan › Global Constraints (speech defaults), Decisions 6, Contracts v1 › `/stt`, Android ports. Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Create in `voice/capture/`: `WavEncoder.kt`, `SilenceDetector.kt`, `PcmSource.kt` (including `AudioRecordSource`), `PushToTalkRecorder.kt`, `CloudSpeechInput.kt`
- Modify (fill the CH-02 stub): `voice/session/VoiceSessionService.kt`
- Modify: `voice/VoiceCaptureModule.kt`
- Test in `voice/capture/`: `WavEncoderTest.kt`, `SilenceDetectorTest.kt`, `PushToTalkRecorderTest.kt`, `CloudSpeechInputTest.kt`

**Interfaces**
- Consumes: `BackendClient`, `SttRequest`, `SttResponse`, `SpeechInput`, `Heard`, `Lang`, `BackendError` (CH-02).
- Produces:
```kotlin
object WavEncoder { fun encodePcm16Mono(pcm: ShortArray, sampleRate: Int = 16_000): ByteArray }
object SilenceDetector { fun rms(frame: ShortArray): Double; fun isSilent(frame: ShortArray, threshold: Double = 500.0): Boolean }
interface PcmSource { fun start(); fun read(buffer: ShortArray): Int; fun stop() }
class AudioRecordSource : PcmSource        // VOICE_RECOGNITION source, 16 kHz, mono, PCM 16-bit
class PushToTalkRecorder(source: PcmSource, frameMs: Int = 100) {
  suspend fun record(maxMs: Long = 30_000, minSpeechMs: Long = 600, trailingSilenceMs: Long = 2_500,
                     noSpeechTimeoutMs: Long = 8_000, stop: Flow<Unit> = emptyFlow()): ShortArray
}
class CloudSpeechInput(recorder: PushToTalkRecorder, backend: BackendClient, stopSignals: Flow<Unit>) : SpeechInput
```
- `record` behaviour:
  - Recording stops on whichever comes first: trailing silence after at least `minSpeechMs` of speech, a `stop` emission, or `maxMs`.
  - It returns an empty array when no speech arrives within `noSpeechTimeoutMs`.
- `CloudSpeechInput.listen` behaviour:
  - An empty recording returns null, with no backend call.
  - Otherwise it sends `SttRequest(audio_b64 = Base64(WAV), mime = "audio/wav", hint_language = null)`.
  - Failure throws `BackendError`, and blank text returns null.
  - Success returns `Heard(text, Lang.fromCode(language), confidence.toFloat(), rawLanguage = raw_language)`.
- `VoiceSessionService` is a foreground service of type `microphone`:
  - Companion: `fun start(context: Context)`, `fun stop(context: Context)`, `val running: StateFlow<Boolean>`.
  - An ongoing notification with the TAP_TO_SPEAK text, a "Stop" action and a debug-only action "Test record 5 s".
  - It stops itself after 30 minutes without a recording.

**Steps**
- [ ] 1. Write the failing `WavEncoderTest`:
```kotlin
@Test fun headerIsCanonicalPcm16Mono() {
  val wav = WavEncoder.encodePcm16Mono(ShortArray(16_000)); val b = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
  assertEquals("RIFF", String(wav, 0, 4)); assertEquals(36 + 32_000, b.getInt(4)); assertEquals("WAVE", String(wav, 8, 4))
  assertEquals(1, b.getShort(20).toInt()); assertEquals(1, b.getShort(22).toInt()); assertEquals(16_000, b.getInt(24))
  assertEquals(32_000, b.getInt(28)); assertEquals(2, b.getShort(32).toInt()); assertEquals(16, b.getShort(34).toInt())
  assertEquals("data", String(wav, 36, 4)); assertEquals(32_000, b.getInt(40)); assertEquals(44 + 32_000, wav.size)
}
```
- [ ] 2. Write the failing `SilenceDetectorTest`: `zerosAreSilent`, and `sineAt3000IsNotSilent` (a 440 Hz sine at amplitude 3000 over 1,600 samples).
- [ ] 3. Write the failing `PushToTalkRecorderTest` with a `ScriptedPcmSource`, which yields frames of speech (sine) or silence (zeros), and virtual time:
```kotlin
@Test fun stopsAfterTrailingSilence() = runTest { assertEquals(16_000 + 40_000, recorder(speech(1_000) + silence(3_000)).record().size) }
@Test fun capsAtMaxMs() = runTest { assertEquals(480_000, recorder(speech(40_000)).record(maxMs = 30_000).size) }
@Test fun stopSignalEndsImmediately() = runTest { assertTrue(recorder(speech(10_000)).record(stop = flowAfter(500)).size <= 9_600) }
@Test fun silenceOnlyReturnsEmpty() = runTest { assertEquals(0, recorder(silence(10_000)).record().size) }
```
- [ ] 4. Write the failing `CloudSpeechInputTest`:
```kotlin
@Test fun returnsHeardFromBackend() = runTest {
  backend.sttReplies += Result.success(SttResponse("mandir ke liye auto", "hi", "hin", 0.91, "elevenlabs"))
  assertEquals(Heard("mandir ke liye auto", Lang.HI, 0.91f, rawLanguage = "hin"), input(speech(1_000)).listen())
  val req = backend.requests.single() as SttRequest
  assertEquals("audio/wav", req.mime); assertNull(req.hint_language); assertEquals("RIFF", String(Base64.getDecoder().decode(req.audio_b64), 0, 4))
}
@Test fun emptyRecordingSkipsBackend() = runTest { assertNull(input(silence(10_000)).listen()); assertTrue(backend.requests.isEmpty()) }
@Test fun backendFailureThrows() = runTest { backend.sttReplies += Result.failure(BackendError("network", "down"))
  assertFailsWith<BackendError> { input(speech(1_000)).listen() } }
```
- [ ] 5. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.voice.capture.*'`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
- [ ] 6. Implement `VoiceSessionService`, and fill in `VoiceCaptureModule`: it exposes `speechInput` and takes the stop signals as a constructor parameter, which CH-50 wires to the overlay's events.
- [ ] 7. Device check. This settles plan › Decision 6.
  1. Start the service from the app's debug screen while Co-helper is on screen.
  2. Switch to Uber and press "Test record 5 s" in the notification.
  3. The debug notification shows the RMS. Expected: it is not silent.

  Record the result per phone in the Log. If capture is blocked while another app is in front, set this card to `blocked` with the details, because the overlay mic design depends on it.
- [ ] 8. Ask the human to approve the commit `feat(voice): push-to-talk capture and microphone session service`.

**Done when**
- The four test classes pass.
- The device check shows non-silent audio recorded while Uber is in front.

## Log
- 2026-11-28 04:57 minSdk is now 29: start the foreground service with ServiceCompat.startForeground and pass the microphone type only on API 30+ (Android 10 has no background-mic restriction); the device check runs on the POCO F1 (Android 10, MIUI 12)
