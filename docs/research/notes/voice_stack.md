# Voice stack for a Hindi, Hinglish and Indian-language elderly voice agent on Android (late November 2026)

Reading notes: every live page and price below was retrieved on 28 Nov 2026 unless another date is given. INR prices exclude GST and USD prices exclude taxes. "VoI" means the Voice of India benchmark (AI4Bharat and Josh Talks, accepted at Interspeech 2026), whose metric is OIWER (orthographically informed word error rate, lower is better). Vendor claims are labelled as such.

## 1. Sarvam AI (Saaras and Saarika STT, Bulbul TTS, Sarvam LLMs, streaming): languages, code-mixing, latency, pricing, free credits, SDKs

### Takeaway
Sarvam has the best measured accuracy on Indian languages in the newest large benchmark (VoI Hindi 5.0 to 6.2, Tamil 14.2 to 14.9, Telugu 18.2 to 18.9), covers 22 Indian languages plus English with an explicit `codemix` output mode, and is cheap (STT Rs 0.49 per minute, Bulbul v4 Flash TTS Rs 2 per 1,000 characters, retrieved 28 Nov 2026). The catches: only a Rs 100 signup credit, no Android or Kotlin SDK (Python and JavaScript only), a 30-second cap on the synchronous REST endpoint, and Sarvam is not a hackathon sponsor.

### Cited Findings
**STT models and features**
- `saaras:v4` is the default, latest and recommended STT model (set `model="saaras:v4"`); `saaras:v3` is legacy and migrating only means changing the model value; Saaras v2.5 (the old `/speech-to-text-translate` endpoint) is deprecated ([Sarvam docs: Saaras](https://docs.sarvam.ai/api/getting-started/models/saaras)).
- Languages: 23 in total, 22 Indian languages plus Indian English (v4 adds Global English): Hindi `hi-IN`, Bengali `bn-IN`, Kannada `kn-IN`, Malayalam `ml-IN`, Marathi `mr-IN`, Odia `od-IN`, Punjabi `pa-IN`, Tamil `ta-IN`, Telugu `te-IN`, Gujarati `gu-IN`, Assamese, Urdu, Nepali, Konkani, Kashmiri, Sindhi, Sanskrit, Santali, Manipuri, Bodo, Maithili, Dogri. The language code is optional; the model auto-detects when it is omitted or set to `unknown` ([Sarvam docs: Saaras](https://docs.sarvam.ai/api/getting-started/models/saaras)).
- Output modes via the `mode` parameter: `transcribe` (default), `translate` (English output only), `verbatim`, `translit` (Romanized output) and `codemix` ([Sarvam docs: Saaras](https://docs.sarvam.ai/api/getting-started/models/saaras)). Sarvam's docs (as excerpted by search) describe `codemix` as writing English words in Latin script and Indic words in native script, with Hinglish and Tanglish as examples ([Sarvam docs: Saaras](https://docs.sarvam.ai/api/getting-started/models/saaras)).
- Keyterms: up to 50 names, places, brands or technical terms per request, on REST, Batch and both WebSocket endpoints, `saaras:v4` only ([Sarvam docs: Saaras](https://docs.sarvam.ai/api/getting-started/models/saaras)).
- Limits: synchronous REST accepts at most 30 seconds of audio; Batch accepts files up to 2 hours ([Sarvam docs: Saaras](https://docs.sarvam.ai/api/getting-started/models/saaras)).
- SDKs and tools listed: Python (`sarvamai`), JavaScript (`sarvamai`), cURL and an MCP server; no Android, Kotlin or Java SDK is listed ([Sarvam docs: Saaras](https://docs.sarvam.ai/api/getting-started/models/saaras)).

**Accuracy and latency**
- Saaras V3 launch post (11 Feb 2026): about 19% WER on IndicVoices, down from about 22% for Saaras V2.5; 19.31% WER on the 10-most-popular-languages subset. It names GPT-4o Transcribe, Gemini 3 Pro, Deepgram Nova 3 and Scribe v2 as comparators but publishes no competitor numbers on the page (vendor-reported) ([Sarvam blog: Introducing Saaras V3](https://sarvam.ai/blogs/asr)).
- Same post: streaming at launch was "Simulated Streaming" (a VAD model plus Saaras V3) over WebSocket; "Realtime Accurate, Balanced and Fast" modes were announced as coming soon, with Fast designed for "sub-150ms response initiation" (a vendor target, not a measurement) ([Sarvam blog](https://sarvam.ai/blogs/asr)).
- VoI results (OIWER): Sarvam Audio: Hindi 5.0, Bengali 6.1, Tamil 14.2, Telugu 18.2, Marathi 9.4. Saarika 2.5: Hindi 6.2, Bengali 8.2, Tamil 14.9, Telugu 18.9, Marathi 10.0. These are the two lowest rows in the table for every one of these five languages. Saaras v3 and v4 do not appear in the table ([Voice of India, arXiv 2604.19151v4](https://arxiv.org/html/2604.19151v4)).
- Trade press on VoI: Gemini "remains competitive with Indian systems" while OpenAI's GPT-4o models trail Sarvam by over 50 percentage points in overall average accuracy ([Analytics India Magazine](https://analyticsindiamag.com/ai-news/ai4bharat-josh-talks-benchmark-flags-55-error-rate-for-openai-in-indian-speech)).

**Pricing (Sarvam docs pricing page, retrieved 28 Nov 2026, INR excluding GST)** ([Sarvam pricing docs](https://docs.sarvam.ai/api/getting-started/pricing))
- Plans: Pay as you go (no monthly fee), Pro Rs 9,999 per month, Growth Rs 49,999 per month, Business Rs 1,99,999 per month (includes Rs 1,99,999 of credits), Enterprise custom.
- Speech to text (real-time, streaming or batch): Rs 0.49 per minute pay-as-you-go, Rs 0.45 Pro, Rs 0.41 Growth, billed per second; with diarization (batch) Rs 0.59 per minute.
- Text to speech: Bulbul v4 Flash Rs 2.00 per 1,000 characters; Bulbul v3 Rs 3.00 per 1,000 characters (pay-as-you-go); instant voice cloning Rs 2.00 per 1,000 characters.
- "Dictate": Rs 0.50 per minute of audio (silence included).
- Text: Translate Rs 2.00, Transliteration Rs 2.00, Language Identification Rs 0.35 per 1,000 characters.
- LLMs per 1M tokens: `sarvam-105b` and `sarvam-105b-conversations` Rs 10 input, Rs 0.25 cached input, Rs 25 output, at introductory pricing through the end of 2026; Sarvam Prism Rs 4 input. Open-weight models are also served through "Token Factory" (for example Gemma 4 31B at Rs 35 input and Rs 90 output).
- Free credits: Rs 100 for each verified user at signup, non-expiring ([Sarvam pricing docs](https://docs.sarvam.ai/api/getting-started/pricing)); contradicted by a search excerpt of Sarvam's marketing pricing page saying every plan starts with Rs 1,000 in free credits ([sarvam.ai API pricing](https://sarvam.ai/api-pricing)). That page's excerpt also showed different 105B prices (Rs 4 input, Rs 16 output).
- Credits are shared across APIs and do not expire, and adding credits does not change the plan or its rate limits ([Sarvam credits and rate limits](https://docs.sarvam.ai/api/getting-started/ratelimits)).
- An older marketplace listing priced Saaras v3 at Rs 30 per hour billed per second, consistent with the current per-minute rate ([AWS Marketplace listing](https://aws.amazon.com/marketplace/pp/prodview-7zok3fqtuzeqg)).

**Bulbul TTS**
- `bulbul:v4-flash` is listed as the latest model and recommended for new integrations; `bulbul:v3` stays the API default when no model is given ([Sarvam docs: Bulbul](https://docs.sarvam.ai/api/getting-started/models/bulbul)).
- Bulbul v3 languages: 11 (Hindi, Bengali, Tamil, Telugu, Gujarati, Kannada, Malayalam, Marathi, Punjabi, Odia, Indian English) ([Sarvam docs: Bulbul](https://docs.sarvam.ai/api/getting-started/models/bulbul)).
- `pace` ranges from 0.5 (slowest) to 2.0 (fastest), default 1.0, and can be set in the streaming WebSocket config call ([Sarvam: adjust the speed](https://docs.sarvam.ai/api/api-guides-tutorials/text-to-speech/how-to/adjust-the-speed.md)).
- Sample rates: REST 8 to 48 kHz, streaming 8 to 24 kHz; another Sarvam page says 32, 44.1 and 48 kHz work over REST and WebSocket with v3, so the docs conflict on WebSocket ([Sarvam docs: Bulbul](https://docs.sarvam.ai/api/getting-started/models/bulbul)).

**Framework integrations**
- LiveKit Agents plugin `livekit-plugins-sarvam` (Python and Node.js), with an `STTRealtime` class for Sarvam's realtime API plus a legacy STT class and TTS; sources disagree on defaults (`saaras:v4` in Python, `saaras:v3` in Node.js) ([LiveKit docs: Sarvam STT](https://docs.livekit.io/agents/models/stt/sarvam); [PyPI livekit-plugins-sarvam](https://pypi.org/project/livekit-plugins-sarvam/)).
- Pipecat: `SarvamSTTService`, `SarvamTTSService` and `SarvamLLMService` under `pipecat-ai[sarvam]`; one Sarvam guide says realtime STT shipped in Pipecat 1.8.0 and `bulbul:v4-flash` in 1.13.0, another says the realtime STT class is still on a feature branch (unresolved conflict) ([Pipecat docs: Sarvam STT](https://docs.pipecat.ai/server/services/stt/sarvam); [Sarvam Pipecat production guide](https://docs.sarvam.ai/api/integration/pipecat-production-guide)).

### Inferences
- Rs 100 of credit buys about 200 minutes of STT at Rs 0.49 per minute, or about 50,000 characters of Bulbul v4 Flash. That covers development and a demo for short push-to-talk commands, but not careless testing; a small top-up (pay-as-you-go needs no monthly fee) is the safe assumption.
- For push-to-talk, the synchronous REST endpoint is the simplest integration from Kotlin (record a WAV clip, POST it, get text). The 30-second cap suits single commands; anything longer needs the WebSocket path.
- `codemix` mode is the natural fit for Hinglish requests ("Mujhe kal subah 9 baje doctor appointment book karni hai"), since downstream LLMs and app search boxes handle English brand words better in Latin script. This is a design inference to verify by testing.
- Keyterms (v4 only, 50 per request) can bias recognition toward app names (Ola, Rapido, Blinkit, Zepto, Practo), family names and saved addresses, which are exactly the words an elderly user's requests turn on.
- VoI tested Saarika 2.5 and Sarvam Audio, not Saaras v4. Treat v4's advantage as plausible but vendor-asserted until tested on the team's own voices.
- Calling Sarvam directly from the app would embed the API key in the APK. A tiny proxy (or a Firebase Function) is the safer pattern even for a hackathon.

### Gaps
- No measured streaming latency for Saaras v4, and no confirmation that the Realtime Accurate, Balanced and Fast endpoints are generally available now (the Feb 2026 post called them "coming soon").
- No published Hinglish-specific (code-mixed) WER for any Sarvam model.
- Pay-as-you-go rate limits were not extracted.
- Conflict on signup credits (Rs 100 in docs against Rs 1,000 on a marketing page) is unresolved.
- No information was gathered on what Sarvam's "Dictate" product does beyond its price line.

## 2. ElevenLabs (Scribe STT, Flash, Turbo, v3 and v4 TTS, Agents with tool calling, Kotlin SDK): Indian-language quality, latency, pricing, client-side tools on Android

### Takeaway
ElevenLabs is the most drop-in Android option: the official Kotlin SDK runs a full agent session over WebRTC and executes the agent's tool calls as Kotlin `ClientTool`s inside the app, which is the hook needed to drive an AccessibilityService. Its 2026 TTS models (v4, v4 Turbo, v3, v3 Conversational) cover all ten major Indian languages, but Flash v2.5 and Multilingual v2 cover only Hindi and Tamil among them. Scribe v2 is mid-pack on Indian speech (VoI Hindi 7.7, Tamil 20.4, Telugu 23.0), and the Free plan's 15 agent minutes will not last a 48-hour build.

### Cited Findings
**Models, languages and latency** ([ElevenLabs models overview](https://elevenlabs.io/docs/overview/models))
- Eleven v4: 90+ languages, including Hindi, Tamil, Bengali, Telugu, Marathi, Gujarati, Kannada, Malayalam, Punjabi and Odia; no latency figure stated.
- Eleven v4 Turbo: about 100 ms median latency (excluding application and network latency), 90+ languages including all ten Indian languages above.
- Eleven v3: 70+ languages including all ten; Eleven v3 Conversational: about 165 ms, same language list.
- Multilingual v2: 29 languages (Hindi and Tamil only among the ten). Flash v2.5: about 100 ms median, 32 languages ("all languages from v2 models plus Hungarian, Norwegian and Vietnamese"), so again only Hindi and Tamil among the ten. Turbo v2.5 is deprecated.
- Scribe v1, v2, v3 (batch) and Scribe v2 Realtime: 90+ languages; Scribe v2 Realtime has a median time to committed transcript of about 150 ms. Scribe v3 Live is suggested for voice agents because it supports turn prediction.
- Eleven Realtime v1 Mini and Max are complete speech-to-speech agent models inside ElevenAgents (recognition, turn-taking, LLM and voice in one choice), using the v4 language list.
- Recommended TTS for the Agents platform: `eleven_v4_turbo`, `eleven_flash_v2_5`, `eleven_flash_v2` (English only) or `eleven_multilingual_v2`; `eleven_v4_turbo` for the most expressive delivery.
- Vendor claims for Scribe v2 Realtime: about 150 ms latency, 90+ languages including Hindi, and the lowest WER of any low-latency ASR model on 30-language FLEURS ([ElevenLabs realtime STT page](https://elevenlabs.io/realtime-speech-to-text); [ElevenLabs blog: Scribe v2 Realtime in Agents](https://elevenlabs.io/blog/scribe-v2-realtime-in-elevenlabs-agents)). Indian trade press headlined it as transcribing "from Kannada to Hindi" in real time ([Analytics India Magazine](https://analyticsindiamag.com/ai-news-updates/from-kannada-to-hindi-elevenlabs-scribe-v2-transcribes-in-real-time)).
- Independent check (VoI OIWER): ElevenLabs Scribe v2: Hindi 7.7, Bengali 10.0, Tamil 20.4, Telugu 23.0, Marathi 12.9; its WER rises from 15.31% to 25.20% between the best and worst audio-quality quartiles ([Voice of India](https://arxiv.org/html/2604.19151v4)). The VoI authors warn that FLEURS scores overstate real-world Indian performance ([Voice of India PDF](https://arxiv.org/pdf/2604.19151)).

**Pricing (API pricing page, retrieved 28 Nov 2026, USD)** ([ElevenLabs API pricing](https://elevenlabs.io/pricing/api))
- Plans: Free $0; Starter $6 per month ($1 first month, promo "ends December 1", year not shown); Creator $22 ($11 first month); Pro $99; Scale $299; Business $990. The usage tables are not labelled by tier, so the per-tier allowances below were mapped by row order (consistent with the FAQ's Free allowance).
- Included per month (Free, Starter, Creator, Pro, Scale, Business): v4-class TTS characters 10K, 75K, 275K, 1.238M, 3.738M, 12.375M; Turbo-class characters 20K, 150K, 550K, 2.475M, 7.475M, 24.75M; Scribe batch hours 5 (FAQ says 4.5), 30, 110, 495, 1,495, 4,950; agent minutes 15, 75, 275, 1,238, 3,738, 12,375; agent concurrency 4, 6, 10, 20, 30, 40. Free also includes 2.5 hours of realtime STT.
- Overage list prices: TTS $0.08 per 1K characters (v4, v3, Multilingual v2) and $0.04 per 1K (v4 Turbo, v3 Conversational, Flash/Turbo); Scribe v3 and v2 batch $0.20 per hour; Scribe v2 Realtime and Scribe v3 Live $0.22 per hour; keyterm prompting add-on $0.05 per hour.
- Agents ("Speech Engine"): $0.08 per minute, $0.16 per minute burst above the concurrency limit. Realtime speech-to-speech models: $0.08 per connected minute plus LLM tokens (Realtime v1 Mini $0.20 input and $6.00 output per 1M tokens; Max $1.80 and $9.00).
- On Free, Voice Library voices cannot be used through the API; pay-as-you-go credits expire 12 months after purchase.

**Android (Kotlin) SDK** ([ElevenLabs Kotlin SDK docs](https://elevenlabs.io/docs/eleven-agents/libraries/kotlin); [elevenlabs-android on GitHub](https://github.com/elevenlabs/elevenlabs-android))
- Gradle artifact `io.elevenlabs:elevenlabs-android`; minimum Android API 21; permissions `INTERNET`, `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS` (runtime mic permission on API 23+). Transport is WebRTC, with LiveKit as a dependency to keep in ProGuard.
- Sessions: a public agent needs only `agentId`; a private agent needs a `conversationToken` minted by your backend with the API key (valid 10 minutes). Start with `ConversationClient.startSession(config, context)`.
- Client tools: implement `ClientTool` with `override suspend fun execute(parameters: Map<String, Any>): ClientToolResult?`, return `ClientToolResult.success(...)` or `ClientToolResult.failure(...)`, or `null` for fire-and-forget tools (`expects_response=false`); register them in the `clientTools` map of `ConversationConfig`; unregistered calls go to `onUnhandledClientToolCall`.
- Callbacks: `onConnect`, `onMessage(source, json)`, `onModeChange` ("speaking" or "listening"), `onStatusChange`, `onVadScore` (0 to 1), `onAudioAlignment`, among others.
- Control: `toggleMute()`, `setMicMuted(true|false)`, `sendUserMessage("...")` (text that triggers a reply), `sendContextualUpdate("...")` (adds context without a reply), `sendUserActivity()` (pauses the agent for about 2 seconds), `endSession()`. The docs do not mention push-to-talk explicitly.

**Turn-taking controls** ([ElevenLabs conversation flow docs](https://elevenlabs.io/docs/eleven-agents/customization/conversation-flow))
- Turn eagerness: Low (waits longer), Standard, High.
- Turn timeout (`conversation_config.turn.turn_timeout`): 1 to 30 seconds, example 7 seconds.
- Soft timeout (`soft_timeout_config`): speaks a filler message after N seconds while waiting for the LLM.
- `max_duration_seconds` caps conversation length.

### Inferences
- The agent can drive the phone by exposing each accessibility primitive (open app, find and tap node, type text, read screen) as a `ClientTool`, or better, a few coarse tools (`start_task`, `confirm_step`, `report_screen`) so the LLM does not micromanage taps. `sendContextualUpdate` can feed screen state ("cart total Rs 420, COD selected") back to the agent without triggering speech.
- Push-to-talk can be emulated by keeping the mic muted and calling `setMicMuted(false)` only while the big button is held (or between tap-start and tap-stop), combined with turn eagerness Low and a long turn timeout, so the agent does not jump in during an elderly speaker's pauses.
- `sendUserMessage` is a clean entry point for text typed or dictated through the Wispr Flow bubble into the app's own text field, so Flow-dictated text and spoken audio can reach the same agent.
- Use `eleven_v4_turbo` (or v3 Conversational) for replies in Bengali, Telugu, Marathi, Gujarati, Kannada, Malayalam, Punjabi or Odia; Flash v2.5 only suits Hindi and Tamil.
- Budget: 15 free agent minutes disappear in a few hours of testing. Starter ($6, 75 minutes) or Creator ($22, 275 minutes) is the realistic floor if the team builds on ElevenAgents; alternatively, call Scribe and TTS directly in a cascaded design to stretch the free 2.5 realtime STT hours and 20K Turbo-class characters.
- Scribe v2's Indian-language accuracy is clearly behind Sarvam and Gemini 3 Pro on VoI, so for Tamil and Telugu users ElevenLabs STT is the weak link even if its TTS and agent tooling are strong.

### Gaps
- Which LLMs ElevenAgents offers in late 2026 and their pass-through prices were not verified.
- No documented timeout for how long a client tool may run before the agent gives up; long accessibility flows may need an immediate "started" result plus later contextual updates.
- Whether the Free plan allows commercial use or requires attribution was not confirmed.
- No VoI or Hinglish numbers for Scribe v3 or Scribe v3 Live (VoI tested Scribe v2).
- The year of the "$1 first month, ends December 1" Starter promotion is not shown on the page.

## 3. Google, OpenAI, Deepgram, AssemblyAI, Azure, and Indian options (Bhashini, AI4Bharat, Smallest.ai, Gnani, Reverie, Krutrim): who handles Hinglish and regional languages best

### Takeaway
On VoI (536 hours of unscripted telephone speech from 36,691 speakers in 15 languages), the Hindi ranking is Sarvam Audio 5.0, Gemini 3 Pro 6.0, Saarika 2.5 6.2, Amazon Transcribe 6.8, ElevenLabs Scribe v2 7.7, IndicConformer 8.2, Gemini 3 Flash 8.3, Microsoft 11.4, Deepgram Nova-3 13.0, AssemblyAI 19.3, GPT-4o Mini Transcribe 19.6 and GPT-4o Transcribe 33.9; the gaps widen sharply for Tamil, Telugu, Bengali and Marathi, where Deepgram, AssemblyAI, Microsoft and OpenAI degrade badly. For realtime speech-to-speech, Gemini Live has a free tier and lists Hindi, Marathi, Tamil, Telugu and an en-IN plus hi-IN bundle, but not Gujarati, Kannada, Malayalam, Punjabi or Indian Bengali. Indian specialists (Gnani, Reverie, Smallest.ai, Bhashini, AI4Bharat open models) are viable but less proven for a 48-hour Android build, and nothing usable was found on Krutrim speech.

### Cited Findings
**Benchmarks**
- VoI dataset: 306,230 utterances, 536 hours, 36,691 speakers, 15 major Indian languages across 139 regional clusters, unscripted telephone conversations, closed-source test set; submitted 21 Apr 2026, v4 on 3 Jul 2026, accepted at Interspeech 2026 ([Voice of India abstract](https://arxiv.org/abs/2604.19151)).
- VoI per-system OIWER (Hindi, Bengali, Tamil, Telugu, Marathi): Sarvam Audio 5 / 6.1 / 14.2 / 18.2 / 9.4; Saarika 2.5 6.2 / 8.2 / 14.9 / 18.9 / 10; Gemini 3 Pro 6 / 8.5 / 15.7 / 21.9 / 10.7; Gemini 3 Flash 8.3 / 12.6 / 19.9 / 27.9 / 16; IndicConformer (AI4Bharat) 8.2 / 10.7 / 19.9 / 23.7 / 13.1; ElevenLabs Scribe v2 7.7 / 10 / 20.4 / 23 / 12.9; Amazon Transcribe 6.8 / 9.1 / 19.3 / 19.7 / 11.3; Microsoft STT 11.4 / 25.4 / 28 / not evaluated / 31.9; Deepgram Nova 3 13 / 28.9 / 67.8 / 43.1 / 43.7; OmniASR LLM 7B 13.7 / 22.8 / 43.1 / 50.7 / 26.3; AssemblyAI Universal 19.3 / 103.8 / 57.4 / 105 / 87.6; GPT-4o Mini Transcribe 19.6 / 21.1 / 51.9 / 81.2 / 30.7; GPT-4o Transcribe 33.9 / 44.9 / 64.2 / 69.3 / 55.6. The paper reports no all-language average per system ([Voice of India, Table 2a](https://arxiv.org/html/2604.19151v4)).
- VoI: Hindi-belt districts cluster below 10% WER while district WER ranges from about 4% (Nainital) to 44% (Mannarakkat); Kerala, interior Karnataka and North Bihar show higher errors; code-mixed English-origin words with non-standard spellings are a named error source, but there is no dedicated code-mix analysis ([Voice of India](https://arxiv.org/html/2604.19151v4)).
- Microsoft STT is not supported for nearly half of the VoI languages ([Analytics India Magazine](https://analyticsindiamag.com/ai-news/ai4bharat-josh-talks-benchmark-flags-55-error-rate-for-openai-in-indian-speech)).
- Vistaar (Interspeech 2023, dated): 59 public test sets in 12 Indian languages; IndicWhisper had the lowest WER on 39 of 59; Hindi averages were IndicWhisper 13.6, NVIDIA model 18.6, Azure 20.0, IndicWav2vec 21.0, Google STT 23.9 ([Vistaar paper](https://arxiv.org/abs/2305.15386); [Vistaar GitHub](https://github.com/AI4Bharat/vistaar)).

**Google**
- Gemini Live API languages (24 entries): Hindi `hi-IN`, an "English (India) en-IN and hi-IN bundle", Marathi `mr-IN`, Tamil `ta-IN`, Telugu `te-IN`, and Bengali only as `bn-BD`; Gujarati, Kannada, Malayalam and Punjabi are absent. Live audio models "can switch between languages naturally during conversation", and output languages can be restricted via the system instructions; 30 prebuilt voices; the page refers to `gemini-3.8-live` ([Vertex AI: configure language and voice](https://docs.cloud.google.com/vertex-ai/generative-ai/docs/live-api/configure-language-voice)).
- Gemini API prices (AI Studio pricing page, retrieved 28 Nov 2026): `gemini-3.8-live`, `gemini-3.8-live-extended-thinking` and `gemini-3.1-flash-live-preview` have a free tier; paid input $0.75 per 1M text tokens and $3.00 per 1M audio tokens (about $0.005 per minute), output $4.50 per 1M text and $12.00 per 1M audio (about $0.018 per minute). `gemini-2.5-flash-native-audio-preview-12-2025`: free tier; $0.50 text and $3.00 audio input, $2.00 text and $12.00 audio output per 1M. TTS `gemini-3.8-flash-tts`: free tier; $0.50 input and $9.00 output per 1M through 31 Dec 2026, doubling from 1 Jan 2027. Cheapest text models: `gemini-2.5-flash-lite` $0.10 input and $0.40 output, `gemini-3.1-flash-lite` $0.25 and $1.50, both with free tiers. `gemini-2.5-flash` is deprecated and routes to `gemini-3.5-flash-lite` on 1 Dec 2026 ([Google AI Studio pricing](https://aistudio.google.com/docs/pricing)).
- Android: Firebase AI Logic lets an Android app call the Live API directly with no backend; developer preview with possible breaking changes; targets API 23+; Firebase BoM 35.1.0 with `firebase-ai`; example model `gemini-2.5-flash-native-audio-preview-12-2025`; `model.connect()` then `session.startAudioConversation(::functionCallHandler)`, where the handler receives `FunctionCallPart` and returns `FunctionResponsePart`; App Check has been automatically enforced in the guided setup since early July 2026; the page notes the conversation "doesn't handle interruptions" ([Android developers: Gemini Live API](https://developer.android.com/ai/gemini/live)). Firebase lists `gemini-live-2.5-flash-native-audio` (Dec 2025) as a Live model, so naming differs across Google pages ([Firebase AI Logic Live API](https://firebase.google.com/docs/ai-logic/live-api)).
- Live API activity detection: setting `realtimeInputConfig.automaticActivityDetection.disabled = true` makes the client send `activityStart` and `activityEnd` itself (manual push-to-talk); `silenceDurationMs` sets the silence needed to commit end of speech, where larger values tolerate longer gaps but add latency ([Gemini Live API reference](https://ai.google.dev/api/live)). A user report says `silenceDurationMs` seemed not to be honored on `gemini-3.1-flash-live-preview` from June 2026 (unconfirmed) ([google-gemini/cookbook issue 1262](https://github.com/google-gemini/cookbook/issues/1262)).
- Cloud Speech-to-Text: the first 60 minutes per month are free for standard recognition SKUs and new customers get up to $300 of credits; Chirp 3 covers "85+ languages and variants" ([Cloud STT pricing](https://cloud.google.com/speech-to-text/pricing/); [Chirp 3 model page](https://cloud.google.com/speech-to-text/v2/docs/chirp_3-model)).
- Android platform STT: `SpeechRecognizer` "is likely to stream audio to remote servers" and "is not intended to be used for continuous recognition"; `createOnDeviceSpeechRecognizer` (API 31) throws `UnsupportedOperationException` when `isOnDeviceRecognitionAvailable` is false; `checkRecognitionSupport` and `triggerModelDownload` (API 33, may prompt the user to approve a download); language detection and language switching result keys (API 34); endpointer parameters can be tuned through `RecognizerIntent` extras, and `stopListening()` ends capture manually ([Android SpeechRecognizer reference](https://developer.android.com/reference/android/speech/SpeechRecognizer)).
- A developer test (2 Oct 2026) with `createOnDeviceSpeechRecognizer`, `hi-IN`, `EXTRA_PREFER_OFFLINE` and Android 14 language switching between hi-IN and en-IN (`LANGUAGE_SWITCH_HIGH_PRECISION`) found English words transliterated into Devanagari, a dangerous plausible-but-wrong error ("dizzy" came back as "डीसी", the letters D-C), and a crash on an Android 12 OnePlus 9R with no on-device recognizer ([HackerNoon](https://hackernoon.com/testing-androids-on-device-speech-recognition-with-hindi-english-code-switching)).
- ML Kit GenAI Speech Recognition offers a Basic mode (the traditional on-device model) and an Advanced mode limited to devices such as Pixel 10 and newer Gemini Nano devices ([ML Kit GenAI Speech Recognition](https://developers.google.com/ml-kit/genai/speech-recognition/android)).
- Android `TextToSpeech.setSpeechRate`: "1.0 is the normal speech rate, lower values slow down the speech (0.5 is half the normal speech rate)" ([Android TextToSpeech reference](https://developer.android.com/reference/android/speech/tts/TextToSpeech)).

**OpenAI**
- VoI: GPT-4o Transcribe Hindi 33.9, Tamil 64.2, Telugu 69.3; GPT-4o Mini Transcribe Hindi 19.6, Telugu 81.2 ([Voice of India](https://arxiv.org/html/2604.19151v4)).
- `gpt-realtime-whisper` transcription is listed at $0.017 per minute ([OpenAI model page](https://developers.openai.com/api/docs/models/gpt-realtime-whisper)); realtime audio is billed per token at about 1 token per 100 ms of user audio and 1 token per 50 ms of assistant audio ([OpenAI realtime costs guide](https://developers.openai.com/docs/guides/realtime-costs)). Third-party pages put `gpt-realtime-2.1` at $32 input and $64 output per 1M audio tokens and the mini at $10 and $20, conflicting with the $4 and $16 shown on OpenAI's `gpt-realtime` page (likely text tokens) ([Cekura](https://www.cekura.ai/blogs/openai-realtime-api-pricing); [OpenAI gpt-realtime](https://developers.openai.com/api/docs/models/gpt-realtime)).

**Deepgram**
- Nova-3 Multilingual code-switches across 10 languages including Hindi (`language=multi`), with keyterm prompting for up to 100 terms; a Feb 2026 retrain claims about 34% (batch) and 21% (streaming) relative WER reduction, mostly in code-switching (vendor) ([Deepgram: Nova-3 multilingual](https://deepgram.com/blog/nova-3-multilingual-major-wer-improvements-across-languages); [Deepgram: Hinglish](https://deepgram.com/blog/hinglish-voice-ai-speech-recognition)).
- VoI: Deepgram Nova 3 Hindi 13.0 but Tamil 67.8, Telugu 43.1, Marathi 43.7 ([Voice of India](https://arxiv.org/html/2604.19151v4)).

**AssemblyAI**
- For real-time languages beyond EN, ES, DE, FR, PT and IT (Hindi included), AssemblyAI points to Universal-3.5 Pro Streaming, which code-switches across 18 languages; an AssemblyAI report claims 32 languages on Universal-3.6 Pro Realtime; the older Universal-Streaming Multilingual tier has no Hindi; pre-recorded Universal covers 99 languages including Hindi ([AssemblyAI realtime language FAQ](https://www.assemblyai.com/docs/faq/language-support-for-real-time-transcription.md); [AssemblyAI multilingual voice agents report](https://www.assemblyai.com/reports/multilingual-voice-agents); [AssemblyAI models](https://www.assemblyai.com/models)).
- VoI: AssemblyAI Universal Hindi 19.3, Bengali 103.8, Telugu 105 (the paper does not say which Universal version) ([Voice of India](https://arxiv.org/html/2604.19151v4)).

**Azure and Amazon**
- Azure Speech free tier (F0): 5 audio hours per month of real-time STT, 0.5M characters per month of neural TTS; regional pages show most rates as placeholders ([Azure Speech pricing](https://azure.microsoft.com/en-gb/pricing/details/cognitive-services/speech-services/)).
- VoI: Microsoft STT Hindi 11.4, Tamil 28.0, Marathi 31.9; Amazon Transcribe Hindi 6.8, Tamil 19.3, Telugu 19.7 ([Voice of India](https://arxiv.org/html/2604.19151v4)).

**AI4Bharat open models**
- IndicConformer: `ai4bharat/indic-conformer-600m-multilingual` on Hugging Face plus per-language IndicConformer models on AIKosh (16 kHz mono WAV input) ([AI4Bharat on Hugging Face](https://huggingface.co/ai4bharat); [AIKosh IndicConformer](https://aikosh.indiaai.gov.in/home/models/details/indic_conformer_model_for_asr.html)). VoI: Hindi 8.2, Tamil 19.9 ([Voice of India](https://arxiv.org/html/2604.19151v4)).
- Indic Parler-TTS: a Hugging Face and AI4Bharat extension of Parler-TTS Mini, fine-tuned on 1,806 hours of Indic and English speech; 69 speakers; sources say 18 or 20 Indic languages plus English; voice, pace and noise are controlled by a text caption; licence shown as Apache-2.0 on Hugging Face but MIT on AIKosh ([Indic Parler-TTS model card](https://huggingface.co/ai4bharat/indic-parler-tts); [AIKosh listing](https://aikosh.indiaai.gov.in/home/models/details/ai4bharat_indic_parler_tts_text_to_speech_model.html)).

**Bhashini**
- Described by aggregators as a free, government-run platform with ASR and TTS across 22 Indian languages; developers register to receive an API key and user ID; community code calls a pipeline endpoint at `dhruva-api.bhashini.gov.in` with ASR and TTS task types; Microsoft says it hosts 300+ language models ([theaifest listing](https://theaifest.pages.dev/tools/bhashini/); [developer write-up](https://dilrajs616.github.io/khalis/week1.html); [community code on Hugging Face](https://huggingface.co/spaces/pvanand/web-server/blob/73677f4c4cbb41e0633c2fc2a2862e5215d11894/ai4b.py); [Microsoft AI First Movers: Bhashini](https://www.microsoft.com/en-in/aifirstmovers/bhashini); [bhashini-api-examples on GitHub](https://github.com/bhashini-ai/bhashini-api-examples)).

**Smallest.ai**
- Pulse STT about $0.004 per minute streaming and $0.003 per minute pre-recorded; Lightning v3.1 TTS about $0.175 per 10K characters (v3.1 Pro $0.195); a third-party listing shows a different TTS price ([Smallest.ai pricing](https://smallest.ai/pricing/models); [apis.io listing](https://apis.io/plans/smallest-ai/smallest-ai-plans-pricing/)). Lightning claims 70+ languages including major Indian languages, and the Pulse model card calls Hindi a particular strength (vendor) ([Smallest.ai vs Sarvam blog](https://smallest.ai/blog/smallest-ai-vs-sarvam-ai); [Pulse model card](https://docs.smallest.ai/waves/model-cards/speech-to-text/pulse)).

**Gnani.ai**
- Vachana STT: 10 languages (bn, en, gu, hi, kn, ml, mr, pa, ta, te, all `-IN`) with automatic language detection and code-switching per the LiveKit plugin listing (Inc42 reports 11, adding Odia and Assamese); REST batch plus WebSocket streaming; API key and user ID; LiveKit and Pipecat plugins; vendor claims P95 streaming latency under 200 ms and 30 to 40% lower WER on low-resource Indian languages; launched under the IndiaAI Mission; training-data claims conflict (1M against 14M hours) ([PyPI livekit-plugins-gnani](https://pypi.org/project/livekit-plugins-gnani/); [Inc42](https://inc42.com/?p=542609); [Gnani Vachana on Hugging Face](https://huggingface.co/gnani-ai/vachana); [LiveKit Gnani docs](https://docs.livekit.io/agents/integrations/stt/gnani/); [Pipecat Gnani docs](https://docs.pipecat.ai/api-reference/server/services/stt/gnani); [MIT Sloan ME](https://www.mitsloanme.com/article/gnani-ai-unveils-vachana-stt-to-tackle-indias-speech-ai-gap); [CXOToday](https://cxotoday.com/media-coverage/gnani-ai-launches-vachana-stt-a-foundational-indic-speech-to-text-model-trained-on-1m-hours-under-india-ai-mission/)).

**Reverie**
- STT in 11 Indian languages (Hindi code `hi`), Streaming and File APIs, cloud or on-premise, with free API credits on the RevUp developer portal; RevUp launched in Dec 2024 supporting 12 Indian languages ([Reverie STT product](https://reverieinc.com/products/speech-to-text-api); [Reverie streaming API](https://docs.reverieinc.com/reference/speech-to-text-streaming-api); [Reverie API guide](https://reverieinc.com/blog/speech-to-text-api-guide/); [Business Standard](https://business-standard.com/content/press-releases-ani/reverie-launches-revup-a-voice-api-platform-supporting-12-indian-languages-124121900739_1.html)).

### Inferences
- For a user base spanning Hindi plus southern and eastern languages, the defensible STT shortlist is Sarvam (best measured), Gemini 3 Pro-class transcription (close behind but a heavier LLM call), and Amazon Transcribe; ElevenLabs Scribe is acceptable for Hindi and Marathi but weaker for Tamil and Telugu. Deepgram, AssemblyAI, Azure and OpenAI transcription should be ruled out for regional languages.
- VoI is telephone-band, unscripted speech. In-app wideband mic audio should score better in absolute terms, but the provider ranking is the best available proxy.
- Gemini Live's language list is the binding constraint for a speech-to-speech design: it suits Hindi, Hinglish (via the en-IN plus hi-IN bundle), Marathi, Tamil and Telugu users, while Gujarati, Kannada, Malayalam, Punjabi and Indian Bengali speakers would need a cascaded STT path.
- Android's on-device recognizer is free and offline-capable but device-dependent (API 31+, model availability), transliterates English words into Devanagari, and produces silent plausible-but-wrong errors, so it is a fallback, not a primary engine.
- Bhashini, IndicConformer and Indic Parler-TTS are attractive on cost and sovereignty but need hosting or unverified quotas; they are poor bets inside a 48-hour window.

### Gaps
- Nothing was found on Krutrim's speech APIs (STT or TTS) despite a targeted search.
- Deepgram and AssemblyAI per-minute prices, and Azure's per-hour list price for Indian regions, were not verified.
- Gemini Live (native audio) accuracy on Indian languages is not benchmarked anywhere found; VoI tested Gemini 3 Pro and 3 Flash as transcribers.
- Chirp 3's Indian-language coverage and Chirp 3's exact SKU price were not confirmed.
- No hands-on source on running IndicConformer on-device on Android.
- Bhashini's official developer docs, quotas and uptime were not verified (claims come from aggregators and community code).
- Gemini free-tier terms (rate limits, use of data for product improvement) were not verified.

## 4. Realtime orchestration on Android (LiveKit Agents, Pipecat, Vapi, Retell, ElevenLabs Agents, Gemini Live): fit for a push-to-talk elderly UX

### Takeaway
Because the agent's tools must run on the phone (AccessibilityService), the two platforms that hand tool calls straight to Kotlin are ElevenLabs Agents (client tools) and Gemini Live through Firebase AI Logic (a function-call handler). LiveKit Agents and Pipecat have solid Android clients and Sarvam or Gnani plugins, but they run the agent loop on a server; Retell has a native Android WebRTC path; and no Vapi Android SDK details were found. For an elderly push-to-talk UX, explicit start and stop control (Gemini manual activity detection, ElevenLabs mic mute plus Low turn eagerness, or a simple client-side cascaded loop) matters more than raw latency.

### Cited Findings
- ElevenLabs Agents: Kotlin SDK over WebRTC (LiveKit underneath), client tools executed in-app, mute control, text and contextual-update injection, VAD score callback ([ElevenLabs Kotlin SDK](https://elevenlabs.io/docs/eleven-agents/libraries/kotlin)); turn eagerness, turn timeout (1 to 30 s) and soft-timeout filler settings ([ElevenLabs conversation flow](https://elevenlabs.io/docs/eleven-agents/customization/conversation-flow)).
- Gemini Live via Firebase AI Logic: no backend needed, function calling through `startAudioConversation(functionCallHandler)`, developer preview, API 23+, App Check enforced, does not handle interruptions ([Android developers: Gemini Live](https://developer.android.com/ai/gemini/live)); manual activity detection (`activityStart` and `activityEnd`) when automatic detection is disabled ([Gemini Live API reference](https://ai.google.dev/api/live)); a sample app exists ([android/ai-samples gemini-live-todo](https://github.com/android/ai-samples/tree/main/samples/gemini-live-todo)).
- LiveKit: Android SDK on Maven Central (`io.livekit:livekit-android`, version 2.23.1 in the search result) and a native Kotlin and Jetpack Compose voice assistant starter app ([LiveKit Android SDK](https://docs.livekit.io/transport/sdk-platforms/android/); [LiveKit Android starter app](https://docs.livekit.io/frontends/start/starter-apps/android/); [Maven Central](https://central.sonatype.com/artifact/io.livekit/livekit-android)). Agents use server-side plugins such as Sarvam and Gnani ([LiveKit Sarvam STT](https://docs.livekit.io/agents/models/stt/sarvam); [LiveKit Gnani](https://docs.livekit.io/agents/integrations/stt/gnani/)).
- Pipecat: a Kotlin Android client SDK with transports for Daily, Gemini, OpenAI WebRTC and SmallWebRTC (no LiveKit transport found) ([Pipecat Android client](https://docs.pipecat.ai/client/android/introduction); [Pipecat Android API reference](https://docs.pipecat.ai/api-reference/client/android/overview)); a Daily guide pairs a Pipecat server agent with an Android client using Gemini Multimodal Live ([Daily blog](https://www.daily.co/blog/build-a-voice-agent-for-android-with-gemini-multimodal-live/)); Sarvam and Gnani services exist server-side ([Pipecat Sarvam STT](https://docs.pipecat.ai/server/services/stt/sarvam); [Pipecat Gnani](https://docs.pipecat.ai/api-reference/server/services/stt/gnani)).
- Retell: native apps (iOS, Android, React Native, Flutter) connect over WebRTC after the server creates a web call; Android needs `INTERNET`, `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS` and `ACCESS_NETWORK_STATE` and should set `MODE_IN_COMMUNICATION` for echo cancellation; if Retell's side stays disconnected for 5 seconds the call ends and must be recreated ([Retell native web call](https://docs.retellai.com/deploy/native-web-call)).
- Other Android voice SDKs seen: Telnyx Android WebRTC SDK with an AI voice assistant guide ([Telnyx Android SDK](https://developers.telnyx.com/docs/voice/webrtc/android-sdk)).

### Inferences
- With LiveKit, Pipecat, Retell or Vapi, the LLM runs on a server, so every accessibility action needs a server-to-phone round trip over a data channel or RPC. That is doable but adds code, hosting and failure modes that a 48-hour team does not need.
- An elderly co-helper is mostly "one request, then several confirm-and-act steps", not free-flowing chat. A cascaded loop owned by the app (record, STT, LLM plan, speak confirmation, wait for the button, act) gives deterministic control over confirmations and long accessibility actions, and full-duplex realtime latency adds little for this flow.
- If the team wants realtime speech-to-speech for the demo's wow factor, Gemini Live with manual activity detection is the cleanest push-to-talk fit (explicit start and end signals, free tier), and ElevenLabs Agents is the cleanest fit with the existing key (mute-based push-to-talk, Low eagerness, long turn timeout).
- Retell's 5-second disconnect rule is risky on flaky Indian mobile networks for an app that also switches between other apps while automating them.

### Gaps
- Whether the Firebase AI Logic Kotlin SDK exposes manual activity control (`activityStart` and `activityEnd`) or only the automatic `startAudioConversation` path was not confirmed.
- Whether Gemini Live sessions survive the app moving to the background while the AccessibilityService operates other apps (audio focus, foreground service needs) was not researched.
- Vapi: a search for a native Android SDK returned Retell, Telnyx, Agora, LiveKit and ElevenLabs material but nothing from Vapi, so its mobile SDK status is unknown. LiveKit Cloud free-tier limits were also not verified.

## 5. Older adults' speech: recognition problems and mitigations

### Takeaway
Research shows older adults hit more recognition and intent errors (disfluent, verbose speech, and voice changes with cognitive decline), and VoI shows that short utterances, very slow or very fast speech, and poor audio push WER up. Mitigations with evidence are slower system speech, explicit or implicit confirmation, easy error recovery, and a one-tap "that is not what I said" path; every candidate stack exposes the needed knobs (turn timeouts, silence duration, TTS pace).

### Cited Findings
**Problems**
- CHI 2026 study: adults with cognitive impairment, including dementia, reading commands to Alexa had significantly higher ASR error rates, linked to acoustic features such as reduced intensity and increased shimmer; few studies report ASR error rates for these groups ([Cohn et al., arXiv 2602.23436](https://arxiv.org/pdf/2602.23436)).
- A month-long deployment of smart speakers in 15 older adults' homes found verbose and disfluent speech made errors particularly common, and frequent intent-recognition errors (not only transcription errors) were a major problem ([Mahmood et al., arXiv 2403.02421](https://arxiv.org/html/2403.02421v3)).
- Benchmarking Whisper and other ASR on older Dutch adults' speech to a health chatbot: some inputs caused high WER, and fine-tuning generic multilingual models on older adults' speech improved performance ([van Dijk et al., arXiv 2508.08684](https://arxiv.org/html/2508.08684v3)).
- Age-related ASR performance gaps "have been largely overlooked" compared with gender and accent bias; 55% of adults aged 50+ already use voice- or text-based AI ([UC Berkeley AgeVoice project](https://www.ischool.berkeley.edu/projects/2025/agevoice-evaluating-voice-ai-aging-place)).
- VoI (Indian speech): speaking rate shows a U-shaped pattern (IndicConformer 27.57% WER for slow, 27.53% very fast, 24.75% moderate); utterances under 2 seconds are hardest (Amazon 10.45% to 18.74%, Microsoft 10.90% to 18.59% from over 5 s to under 2 s); degraded audio raises WER (Gemini 3 Pro 13.42% to 23.44%); models do 3.1 to 4.3 points better on female speech; and "younger speakers (18 to 22) show higher error rates than older speakers (46 plus)" ([Voice of India](https://arxiv.org/html/2604.19151v4)).
- On Hindi and English code-switching with an elderly speaker (the author's mother), Android's on-device recognizer returned a plausible but wrong Hindi word for "dizzy", which the author calls more dangerous than an obvious error ([HackerNoon](https://hackernoon.com/testing-androids-on-device-speech-recognition-with-hindi-english-code-switching)).

**Mitigations with evidence**
- Elderly people speak more slowly to a voice robot than to a person and expect slower feedback speech; faster speakers expect faster feedback; longer replies go with a slower expected rate ([Frontiers in Psychology 2023, "Talk like me"](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC10132265/)).
- The MATCH project review found older people particularly affected by voices that spoke too fast, wrong keystrokes and missing error recovery; it discusses explicit confirmation, implicit confirmation (repeating agreed information) and no confirmation, aiming to reduce working-memory load ([Vipperla et al., Edinburgh CSTR](https://www.cstr.ed.ac.uk/downloads/publications/2012/08-vipperla-2013.pdf)).
- CMU's GetGoing dialog system for seniors confirms that the user understood the system output and had time to write it down ([CMU GetGoing, arXiv 1909.01322](https://arxiv.org/pdf/1909.01322)).
- A "That's not what I said" button that deletes the transcript and re-records through a cloud route was the practical fix in the Android test ([HackerNoon](https://hackernoon.com/testing-androids-on-device-speech-recognition-with-hindi-english-code-switching)).

**Knobs available in the candidate stacks**
- ElevenLabs Agents: turn eagerness Low, turn timeout up to 30 s, soft-timeout filler messages ([ElevenLabs conversation flow](https://elevenlabs.io/docs/eleven-agents/customization/conversation-flow)).
- Gemini Live: larger `silenceDurationMs` tolerates longer pauses at the cost of latency, or disable automatic activity detection for manual control ([Gemini Live API reference](https://ai.google.dev/api/live)).
- Android SpeechRecognizer: endpointer parameters via `RecognizerIntent` extras and manual `stopListening()` ([Android SpeechRecognizer reference](https://developer.android.com/reference/android/speech/SpeechRecognizer)).
- TTS rate: Sarvam Bulbul `pace` 0.5 to 2.0 ([Sarvam: adjust the speed](https://docs.sarvam.ai/api/api-guides-tutorials/text-to-speech/how-to/adjust-the-speed.md)); Android `setSpeechRate` (0.5 is half speed) ([Android TextToSpeech](https://developer.android.com/reference/android/speech/tts/TextToSpeech)).
- Vocabulary biasing: Sarvam keyterms (50, v4) ([Sarvam Saaras](https://docs.sarvam.ai/api/getting-started/models/saaras)); Deepgram keyterm prompting (100 terms) ([Deepgram Hinglish](https://deepgram.com/blog/hinglish-voice-ai-speech-recognition)); ElevenLabs keyterm prompting add-on ([ElevenLabs API pricing](https://elevenlabs.io/pricing/api)); Wispr API `dictionary_context` ([Wispr request schema](https://api-docs.wisprflow.ai/request_schema.md)).

### Inferences
- Design defaults to test with real elderly speakers: push-to-talk (hold or tap-start and tap-stop) instead of automatic endpointing; if automatic, a 2 to 3 second end-of-speech silence; TTS rate about 0.85 to 0.9 of normal, in short sentences; read back the parsed intent ("Aapne kaha: kal subah 9 baje Dr. Sharma ke saath appointment. Sahi hai?") with large Yes and No buttons as well as voice; a visible transcript plus "Galat suna" (misheard) and re-record button; for money or irreversible steps, explicit confirmation every time.
- Because very short utterances are hardest, prompts should invite full sentences ("Boliye, kya karna hai?") and yes or no answers should also be accepted by button, not only by voice.
- VoI's "older" bucket starts at 46, so it says nothing about 70-plus speakers with tremor or cognitive decline; the CHI and Dutch studies are the better evidence for that group.
- Intent errors matter as much as transcription errors, so the LLM should restate its understanding before acting, and the agent's prompts should accept rambling, story-like requests.

### Gaps
- No study was found that gives specific endpointing or silence-timeout values for older speakers.
- No ASR benchmark of elderly Indian speakers (Hindi or regional languages) was found.
- No tremor-specific ASR evaluation was found in the searches run.

## 6. Wispr Flow: platforms, developer offerings, integration paths, and how others use it

### Takeaway
Wispr Flow runs on Mac, Windows, iOS (with a Flow keyboard) and, since 23 Feb 2026, Android, where it is not a keyboard but a floating bubble that inserts text through its own Accessibility service into standard text fields (Android 13+, internet required, Hindi or Hinglish chosen manually, no auto-detect on Android). A Voice Interface API exists (WebSocket and REST, context-aware, 16 kHz WAV) but is "only available by exclusive access" to approved organizations, there is no public Android SDK or intent to trigger Flow, and the documented legitimate ways to "use Flow" in Wispr-backed hackathons are building by voice and showing usage evidence.

### Cited Findings
**Platforms and Android behaviour**
- Android app launched 23 Feb 2026, after Mac, Windows and iOS (June 2025) ([TechCrunch](https://techcrunch.com/2026/02/23/wispr-flow-launches-an-android-app-for-ai-powered-dictation); [Wispr changelog](https://roadmap.wisprflow.ai/changelog/wispr-flow-is-now-live-on-android-robotrocket)).
- On Android, Flow runs alongside the existing keyboard as a floating bubble that appears in text fields; it is not a keyboard replacement ([Wispr Flow Android page](https://wisprflow.ai/android); [Fast Company](https://www.fastcompany.com/91499738/zoom-flow-dictation-android-gboard-alternatives); [9to5Google](https://9to5google.com/2026/02/23/flow-dramatically-improves-android-voice-typing-without-replacing-gboard/)). iOS has a "Flow keyboard" ([Wispr free-tier help article](https://docs.wisprflow.ai/articles/4760791189)).
- Android requirements: Android 13 or later; internet required (no offline mode); works in most apps with standard text fields, while some apps with custom input systems may not be supported ([Wispr Flow Android page](https://wisprflow.ai/android)).
- Android permissions: Accessibility ("Use Wispr Flow", required to insert dictations; Flow "reads on-screen content but does not control gestures or read key presses"), Display over other apps (for the bubble), Microphone, optional Notifications, optional battery-optimization exemption ([Wispr Android install guide](https://docs.wisprflow.ai/articles/2809924024-android-download-installation-guide)).
- Bubble behaviour: appears when an editable field is tapped and the keyboard opens; tap to start and stop, or hold while speaking and release to submit; if insertion fails, text goes to the clipboard; the bubble is hidden in password, number and phone inputs and in selected banking, payment and financial apps ([Wispr Android install guide](https://docs.wisprflow.ai/articles/2809924024-android-download-installation-guide)).

**Languages**
- Hinglish "writes Hindi in Latin letters and formats English normally"; Flow does not detect Hinglish automatically and it must be selected explicitly; Hindi and Hinglish are a mutually exclusive pair; Flow detects one language per dictation, not per word; "Android has no Auto-detect entry"; Tamil, Bengali and Urdu cannot be identified from speech and must be selected explicitly ([Wispr: use Flow with multiple languages](https://docs.wisprflow.ai/articles/3191899797-use-flow-with-multiple-languages)).
- Wispr lists 100+ languages including Bengali, Tamil, Telugu, Malayalam, Kannada, Gujarati, Marathi, Punjabi, Assamese and Sanskrit, and says some standard speech models perform poorly on Hindi, Marathi, Thai and Tamil ([Wispr: speak in 100 languages](https://docs.wisprflow.ai/articles/5949239711-speak-in-100-languages); [Wispr: why supporting 100 languages is hard](https://wisprflow.ai/post/supporting-languages)).
- TechCrunch (9 May 2026): India is Wispr Flow's second-largest market by users and revenue and its fastest-growing; 14% of installs from Oct 2025 to Apr 2026; usage in India is about 50:50 desktop and mobile; a Hinglish voice model entered beta earlier in 2026; over the next 12 months Wispr plans to let users switch between English and Indian languages beyond Hindi; India annual plans cost Rs 320 per month since December (2025); no API or developer plans were mentioned ([TechCrunch](https://techcrunch.com/2026/05/09/voice-ai-in-india-is-hard-wispr-flow-is-betting-on-it-anyway/)).

**Consumer pricing**
- Free tier has a weekly word allowance that "differs by platform and account", shared across devices, with a fixed Sunday reset; on Android the block message is "No words remaining"; trials have no weekly limit ([Wispr free-tier help article](https://docs.wisprflow.ai/articles/4760791189)). Unlimited Android dictation was free at launch ([Wispr Flow Android page](https://wisprflow.ai/android)). Third-party guides cite about 1,000 words per week on Android now (unverified) ([eesel.ai](https://www.eesel.ai/blog/wispr-flow-pricing)).
- Pro: $12 per user per month on the official page (annual), $15 billed monthly per third parties ([Wispr pricing](https://wisprflow.ai/pricing); [eesel.ai](https://www.eesel.ai/blog/wispr-flow-pricing)). A free unlimited student plan appeared in July 2026 and was reverted about a week later ([usagepricing.com](https://www.usagepricing.com/blueprint/activity/wisprflow-2026-08-11-student-plan-reverted)).

**Developer offerings (Voice Interface API)**
- Access: "Flow API is only available by exclusive access"; "Your organization must be approved by the Flow team before you can use access the dashboard"; keys are created at `platform.wisprflow.ai` and shown once; contact `enterprise@wisprflow.ai` ([Wispr API quickstart](https://api-docs.wisprflow.ai/quickstart)). A search-engine excerpt of the introduction page said Wispr is not currently offering the API, has an exclusive set of partners and is not taking new partnerships, but the fetched introduction page did not show that text (conflict) ([Wispr API introduction](https://api-docs.wisprflow.ai/introduction)).
- Interfaces: WebSocket streaming to `/ws` (recommended), REST `POST /api` (slower), a Warm Up API, and client-side auth with JWT access tokens (generate, revoke one, revoke all) so clients connect directly ([Wispr API introduction](https://api-docs.wisprflow.ai/introduction); [Wispr API docs index](https://api-docs.wisprflow.ai/llms.txt)).
- Features: auto-edits (applying a mid-sentence correction), filler removal and concise phrasing, name correction; "100+ languages" ([Wispr API introduction](https://api-docs.wisprflow.ai/introduction)).
- Request schema: `audio` (base64 16 kHz WAV, max 25 MB or 6 minutes); `language` (list of ISO 639-1 codes; one code forces that language; omitted means less accurate autodetect); `context` with `app.name`, `app.type` (`email`, `ai`, `other`), `dictionary_context`, `user_first_name` and `user_last_name`, `textbox_contents` (before, selected, after), `screenshot`, `content_text` or `content_html`, and `conversation` (id, participants, messages with roles) ([Wispr request schema](https://api-docs.wisprflow.ai/request_schema.md)). Hinglish has no ISO 639-1 code, and the page does not say how to request it.
- Billing: "All models are charged based on usage tokens"; usage is shown near-realtime; billed monthly after credits run out; no dashboard API limits ([Wispr usage and billing](https://api-docs.wisprflow.ai/usage_billing.md)).
- Third-party integrator docs: API keys come from Wispr's enterprise team, the default endpoint is `https://platform-api.wisprflow.ai`, one model `flow-v1`, usage billed through the Wispr enterprise account, and ffmpeg is needed server-side for transcoding ([PipesHub: Wispr Flow STT](https://docs.pipeshub.com/ai-models/stt/wispr-flow)).
- The only partner programme found is an affiliate and referral agreement, not a technical integration programme ([Wispr affiliate terms](https://wisprflow.ai/affiliates/terms)).

**How others have incorporated it**
- WeMakeDevs "No Hands: The Wispr Challenge" (16 to 31 Oct 2026): participants uploaded weekly Wispr usage cards (screenshots from the desktop app's Insights), "Judges look at how much of your writing went through Flow", a "Most Wispr Usage" prize ranked by words dictated in any app, and "Winners' numbers are confirmed with Wispr before prizes are sent"; submissions needed a working project link, a demo video of up to 2 minutes, the usage card and a description of how Wispr was used ([WeMakeDevs](https://www.wemakedevs.org/wispr)).
- Product Space Agentic AI Hackathon (31 Oct 2026, with Wispr Flow): "How well you use it counts for 20% of your score"; "Judges look at how you used your voice with Wispr Flow to build"; other weights were prototype quality and UX 20%, AI integration 20%, problem understanding 15%, LinkedIn content 15%, innovation 10% ([Product Space](https://theproductspace.in/ai-hackathon-details)).
- PipesHub lists Wispr Flow as a selectable STT provider via an enterprise API key ([PipesHub](https://docs.pipeshub.com/ai-models/stt/wispr-flow)).

### Inferences
- The team's plan "users dictate through the Wispr Flow keyboard" needs a correction for Android: there is no Flow keyboard on Android, but the bubble achieves the same result in any standard `EditText` or text field in the team's own app, and the agent then receives plain text. It will not fire from the app's own big mic button, because no public intent or SDK exists to trigger Flow programmatically.
- Legitimate in-product fits, in order of value: (a) an optional "type with your voice" text box in the app (caregiver setup of contacts, addresses and medicine names; or correcting a misheard request) that works with the Flow bubble and routes text to the same agent; (b) when the agent reaches a free-text field in a third-party app (delivery instructions, symptoms in a doctor booking), it focuses the field so the keyboard and the Flow bubble appear and prompts the user to tap the bubble and speak; (c) only if Wispr grants API access, using the Voice Interface API as the dictation engine with `app.type="ai"`, `dictionary_context` (contacts, app names) and `conversation` history.
- For elderly users, the bubble is a second, small tap target that needs per-user setup (Android 13+, Accessibility, overlay, language selection, Hindi or Hinglish chosen up front, weekly cap on Free). It is better as a demo of Flow inside the product and as a caregiver tool than as the primary input.
- Two Accessibility services (the team's agent and Flow) will run at once. Android generally lets several accessibility services be enabled together (not verified in this research), but whether the agent's node actions interfere with Flow's text insertion is untested and should be tried on day one.
- Calling Wispr's API without approval, or reverse-engineering the app's private endpoints, would not be legitimate; the honest paths are building with Flow, the bubble, and asking for sanctioned API access.

### Gaps
- No public Android SDK, intent, deep link or accessibility contract for triggering Flow from another app was found.
- No public example of a third-party Android app embedding Flow was found.
- Token prices for the Voice Interface API, response schema and Hinglish handling in the API are not public.
- The exact Android free-tier word cap is not stated in official docs.
- Whether Flow's Accessibility service conflicts with another app's AccessibilityService has no source.

## 7. The "India Runs on Voice" hackathon (Scaler x Wispr Flow): public rules that affect integration

### Takeaway
"India Runs on Voice" is a three-round national hackathon (5 Nov to 13 Dec 2026). Round 2 is a timed online build on a single problem statement released 27 Nov, with submission on 29 Nov per both the official page and PTI, one day earlier than the team's assumed 30 Nov. The finale is on 13 Dec in Bengaluru and the prize pool is Rs 30 lakh. Public material says Flow should be used to ideate, write specs, prompt AI coding tools and document "by voice", and that the product must be voice-first. Judging weights, submission format, Flow-usage verification and third-party API rules are released per round, so nothing public prohibits Sarvam or ElevenLabs.

### Cited Findings
- Organisers and dates: Scaler and Wispr Flow; hackathon 5 Nov to 13 Dec 2026; registration closed 27 Nov 2026, 11:59 pm IST. Round 1 (online warm-up): Idea opens 5 Nov, Prompt opens 13 Nov, Impact opens 20 Nov, closes 26 Nov. Round 2 (online build): problem statement live 27 Nov, build submission 29 Nov, shortlist announced 2 Dec. Round 3 (on-campus finale): 13 Dec ([India Runs on Voice official page](https://hackos.scaler.com/wispr/)). A search-engine summary attributed a 29 Nov registration close to this page, but the fetched page itself says 27 Nov, matching PTI.
- PTI coverage (18 Nov 2026): problem statements released 27 Nov with submission by 29 Nov; Round 2 includes an online masterclass with Wispr Flow (idea identification, a one-hour hands-on build to a proof of concept, prototype evaluation); 24-hour finale on 13 Dec at Scaler's Bengaluru campus, where the "top 1,000 teams advance" per the article (the official page gives no number); investors Nexus Venture Partners and Together Fund take part; target of 100,000+ registrations focused on Tier 2 and Tier 3 cities ([The Tribune, PTI](https://www.tribuneindia.com/news/business/scaler-and-wispr-flow-launch-india-runs-on-voice-a-nationwide-hackathon-to-build-voice-first-solutions-for-bharat-2-2); [The Wire, PTI](https://m.thewire.in/article/ptiprnews/scaler-and-wispr-flow-launch-india-runs-on-voice-a-nationwide-hackathon-to-build-voice-first-solutions-for-bharat)).
- How Flow is meant to be used: "participants will use Wispr Flow to develop ideas, draft specifications, interact with AI coding tools, and document their work through speech", and teams must build voice as the primary interface of their solutions ([The Tribune, PTI](https://www.tribuneindia.com/news/business/scaler-and-wispr-flow-launch-india-runs-on-voice-a-nationwide-hackathon-to-build-voice-first-solutions-for-bharat-2-2)). The official page says tools should be "built hands-free with Wispr Flow" and Round 2 builds are made "by voice", without stating whether Flow is mandatory or how it is checked ([official page](https://hackos.scaler.com/wispr/)).
- Tracks (Round 1, pick one): Civic services, Healthcare, Education, Small business, Everyday access; Round 2 uses one problem statement for all teams "rooted in a real Indian need" ([official page](https://hackos.scaler.com/wispr/)).
- Eligibility: India-based students and working professionals aged 18+; solo or teams of up to 3; team locked after the first submission; free ([official page](https://hackos.scaler.com/wispr/)).
- Tools: "Use the editor, terminal and AI tools you like, such as ChatGPT, Claude or Cursor"; build in any Indian language, and the page says Flow "detects the language you're speaking" and handles mid-sentence switching ([official page](https://hackos.scaler.com/wispr/)). This conflicts with Wispr's help docs, which say Android has no auto-detect and Hinglish must be selected ([Wispr multi-language docs](https://docs.wisprflow.ai/articles/3191899797-use-flow-with-multiple-languages)).
- Judging and submission: criteria and per-round rules are "shared in that round's details when it goes live"; no weights, formats or third-party API rules on the public page; a "Terms" link exists but its text was not visible ([official page](https://hackos.scaler.com/wispr/)).
- Prizes: Rs 30 lakh across 15 teams: 1st Rs 7 lakh, 2nd Rs 5 lakh, 3rd Rs 3 lakh, 4th to 15th Rs 1.25 lakh each, plus 12 months of Flow Pro per member for winners; every Round 1 builder gets 1 month of Flow Pro free; also a sponsored Singapore trip and a Wispr interview (eligibility not stated) ([official page](https://hackos.scaler.com/wispr/); [The Tribune, PTI](https://www.tribuneindia.com/news/business/scaler-and-wispr-flow-launch-india-runs-on-voice-a-nationwide-hackathon-to-build-voice-first-solutions-for-bharat-2-2)). A third-party listing calls it "Build Out Loud" with the same Rs 30 lakh for the top 15 teams ([Startup Grants India](https://www.startupgrantsindia.com/scaler-wispr-flow-build-out-loud-hackathon)).
- Support: `wispr.support@scaler.com` and a Discord server ([official page](https://hackos.scaler.com/wispr/)).
- Wispr's India Head said voice is changing "how technology gets made", and that the process becomes more natural when developers speak ideas and instructions to their tools ([The Tribune, PTI](https://www.tribuneindia.com/news/business/scaler-and-wispr-flow-launch-india-runs-on-voice-a-nationwide-hackathon-to-build-voice-first-solutions-for-bharat-2-2)).

### Inferences
- Deadline risk: both primary sources say Round 2 submissions are due 29 Nov 2026, not 30 Nov. The team should confirm the exact cutoff time on its dashboard or Discord immediately.
- The elderly co-helper fits the "Everyday access" and "Healthcare" tracks, but Round 2 has one shared problem statement (released 27 Nov to registrants). The pitch should map explicitly onto that statement's wording.
- Given how sister Wispr hackathons scored Flow usage (usage-card screenshots, words dictated, 20% of score for "how you used your voice with Wispr Flow to build"), the safest evidence pack is: Flow Insights or usage stats screenshots, a short screen recording of dictating prompts into the AI coding tool and of the in-app Flow bubble path, and a README section "How we used Wispr Flow".
- Using non-sponsor APIs (Sarvam, ElevenLabs, Google) is not prohibited by anything public; the risk is only if the Round 2 rules (not public) say otherwise. Showing Flow prominently in both the build process and the product hedges the judging risk.

### Gaps
- Round 2's problem statement text, judging criteria, submission format (video, APK, repo, deck) and Flow-usage verification method are not public.
- The hackathon Terms (including any rule on third-party APIs) could not be read.
- Whether the user's 30 Nov date reflects an extension communicated privately is unknown.
- The "top 1,000 teams" finale figure appears only in the PTI piece.

## 8. Recommended voice pipeline for a 48-hour build, and a zero-cost fallback

### Takeaway
Recommended: a client-orchestrated, push-to-talk cascade (the big mic button, then Sarvam Saaras v4 or ElevenLabs Scribe for STT, an LLM planner with on-device accessibility tools and spoken confirmation gates, then ElevenLabs v4 Turbo or Sarvam Bulbul TTS at a slower pace), with Wispr Flow used to build the app and as an optional in-app dictation path. Zero-cost fallback: Android SpeechRecognizer plus a Gemini free-tier text model plus Android TextToSpeech, or the Gemini Live free tier with function calling.

### Cited Findings
- STT accuracy on Indian speech favours Sarvam, then Gemini 3 Pro and Amazon, then ElevenLabs Scribe v2 and IndicConformer ([Voice of India](https://arxiv.org/html/2604.19151v4)).
- Sarvam: Rs 0.49 per minute STT, Rs 2 per 1K characters for Bulbul v4 Flash, Rs 100 signup credit ([Sarvam pricing docs](https://docs.sarvam.ai/api/getting-started/pricing)); `codemix` mode, keyterms, 30-second REST cap, Python and JS SDKs only ([Sarvam Saaras](https://docs.sarvam.ai/api/getting-started/models/saaras)); Bulbul `pace` 0.5 to 2.0 ([Sarvam speed](https://docs.sarvam.ai/api/api-guides-tutorials/text-to-speech/how-to/adjust-the-speed.md)).
- ElevenLabs: `eleven_v4_turbo` covers all ten major Indian languages at about 100 ms ([ElevenLabs models](https://elevenlabs.io/docs/overview/models)); Free includes 20K Turbo-class characters, 2.5 h realtime STT and 15 agent minutes ([ElevenLabs API pricing](https://elevenlabs.io/pricing/api)); Kotlin client tools ([Kotlin SDK](https://elevenlabs.io/docs/eleven-agents/libraries/kotlin)).
- Gemini: Live and Flash-Lite text models have free tiers ([AI Studio pricing](https://aistudio.google.com/docs/pricing)); Live supports function calling from Kotlin via Firebase AI Logic ([Android Gemini Live](https://developer.android.com/ai/gemini/live)) and manual activity detection ([Live API reference](https://ai.google.dev/api/live)); Live does not list Gujarati, Kannada, Malayalam or Punjabi ([Vertex language list](https://docs.cloud.google.com/vertex-ai/generative-ai/docs/live-api/configure-language-voice)).
- Android built-ins: on-device recognizer (API 31+) with Hindi and language switching (API 34) ([SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer)); `setSpeechRate` ([TextToSpeech](https://developer.android.com/reference/android/speech/tts/TextToSpeech)).
- Free allowances elsewhere: Google Cloud STT 60 min per month plus $300 new-customer credit ([Cloud STT pricing](https://cloud.google.com/speech-to-text/pricing/)); Azure 5 h STT and 0.5M neural TTS characters per month ([Azure pricing](https://azure.microsoft.com/en-gb/pricing/details/cognitive-services/speech-services/)).
- Wispr Flow: bubble on Android 13+ via Accessibility ([Wispr Android guide](https://docs.wisprflow.ai/articles/2809924024-android-download-installation-guide)); API by exclusive access only ([Wispr quickstart](https://api-docs.wisprflow.ai/quickstart)); hackathon expects Flow in the build process ([The Tribune, PTI](https://www.tribuneindia.com/news/business/scaler-and-wispr-flow-launch-india-runs-on-voice-a-nationwide-hackathon-to-build-voice-first-solutions-for-bharat-2-2)).

### Inferences
**Side-by-side summary (synthesised from the cited findings in sections 1 to 7; VoI numbers are OIWER, prices retrieved 28 Nov 2026)**

| Option | Hindi (VoI) | Tamil / Telugu (VoI) | Latency (vendor) | Android path | Price | Free allowance |
|---|---|---|---|---|---|---|
| Sarvam STT (VoI tested Sarvam Audio, Saarika 2.5; v4 untested) | 5.0 to 6.2 | 14.2 to 14.9 / 18.2 to 18.9 | sub-150 ms target (Realtime Fast) | REST or WebSocket from Kotlin; no Android SDK | Rs 0.49/min | Rs 100 credit |
| ElevenLabs Scribe v2 Realtime | 7.7 | 20.4 / 23.0 | about 150 ms | WebSocket, or inside Agents Kotlin SDK | $0.22/h | 2.5 h realtime |
| Gemini 3 Pro / 3 Flash (as transcribers) | 6.0 / 8.3 | 15.7 / 21.9 and 19.9 / 27.9 | not stated | Firebase AI Logic | per token | free tier |
| Gemini Live native audio | not benchmarked | Tamil and Telugu listed | realtime | Firebase AI Logic Kotlin, dev preview | $3/1M audio in, $12/1M audio out | free tier |
| Amazon Transcribe | 6.8 | 19.3 / 19.7 | not researched | not researched | not verified | not verified |
| AI4Bharat IndicConformer | 8.2 | 19.9 / 23.7 | self-hosted | needs a server | open model | n/a |
| Microsoft / Deepgram / AssemblyAI / GPT-4o Transcribe | 11.4 / 13.0 / 19.3 / 33.9 | weak to very weak | various | various | various | Azure 5 h/month |
| Android SpeechRecognizer | not benchmarked | device-dependent | on-device possible | built in (API 31+ for on-device) | free | free |
| Wispr Flow bubble | not benchmarked | must select language | not stated | separate app, Android 13+ | Free (weekly cap) or Pro | 1 month Pro for Round 1 builders |

TTS: ElevenLabs `eleven_v4_turbo` (all ten Indian languages, about 100 ms, $0.04 per 1K chars class) or v3 Conversational; Sarvam Bulbul v4 Flash (Rs 2 per 1K chars, pace control, 11 languages); Gemini 3.8 Flash TTS (free tier); Android TextToSpeech (free, rate control).

**Recommended 48-hour pipeline: push-to-talk cascade, tools on the device**
1. Capture: the app's own big mic button, hold-to-talk or tap-start and tap-stop, recording 16 kHz mono PCM with `AudioRecord`. Avoid automatic endpointing for the main request; if used, allow 2 to 3 seconds of silence.
2. STT, primary: Sarvam `saaras:v4` over REST (clips of 30 s or less), `mode=codemix` for Hinglish users or `transcribe` for others, language from the user's profile (hi-IN, ta-IN and so on) or auto-detect, keyterms for app names, contact names and localities. Route through a tiny proxy so the key is not in the APK. Secondary (existing key): ElevenLabs Scribe v2 Realtime, best for Hindi and Marathi users.
3. Understand and confirm: the LLM (any tool-calling model; Gemini 3.1 Flash-Lite on the free tier keeps cost at zero) returns a structured intent plus a one-sentence read-back in the user's language; speak it and show it with large Yes and No buttons plus a "misheard, say again" button.
4. Act: the AccessibilityService executes steps; before every consequential step (booking, paying, ordering with Cash on Delivery), pause, speak a short confirmation and wait for Yes by button or push-to-talk.
5. Speak: ElevenLabs `eleven_v4_turbo` for all languages (or Flash v2.5 for Hindi and Tamil only), or Sarvam `bulbul:v4-flash` with `pace` about 0.85; keep sentences short and cache fixed prompts ("Kya main aage badhoon?") as audio files to save credits and latency.
6. Degrade gracefully: on network or API failure, fall back to Android SpeechRecognizer and Android TTS automatically.

**Alternative if wiring speed matters most: ElevenLabs Agents end to end**
- One Kotlin SDK covers STT, LLM, TTS, turn-taking and client tools; use `eleven_v4_turbo`, turn eagerness Low, turn timeout of 10 to 15 s, mute-based push-to-talk, coarse client tools, and `sendContextualUpdate` for screen state. Budget for the Starter or Creator plan, since 15 free minutes will not cover development.

**Zero-cost fallback**
- Option Z1 (fully free, partly offline): Android `SpeechRecognizer` (on-device where `isOnDeviceRecognitionAvailable` is true, otherwise the default online recognizer) with `hi-IN` plus language switching to en-IN on Android 14+, then a Gemini free-tier text model for planning, then Android `TextToSpeech` with a Hindi voice and `setSpeechRate(0.85f)`. Expect Devanagari transliteration of English words and silent misrecognitions, so the read-back confirmation is mandatory.
- Option Z2 (free realtime): Gemini Live free tier (`gemini-2.5-flash-native-audio-preview-12-2025` as in the Android guide, or a 3.x Live model if Firebase supports it) via Firebase AI Logic, with function calling into the AccessibilityService; covers Hindi, Hinglish, Marathi, Tamil and Telugu, but not Gujarati, Kannada, Malayalam or Punjabi.
- Stretch free credits across providers during development: Sarvam Rs 100, ElevenLabs Free (2.5 h realtime STT, 20K Turbo-class characters), Google Cloud STT 60 min per month, Azure 5 h per month.

**Where Wispr Flow fits legitimately (without the API)**
- Build with it: dictate prompts into Cursor, Claude or ChatGPT, specs, the README, commit messages and the demo script by voice; keep Flow usage screenshots and a short screen recording as evidence, mirroring how Wispr's sister hackathons checked usage.
- In the product: give the app a standard text field ("Likh kar ya Flow se boliye") that accepts Flow-bubble dictation and feeds the same agent; optionally have the agent open third-party free-text fields and invite the user to dictate there with Flow. State clearly in the submission that the primary mic uses a separate STT API, and that Flow is the dictation layer for text fields.
- Ask the organisers (`wispr.support@scaler.com`, Discord) and `enterprise@wisprflow.ai` whether hackathon teams can get temporary Voice Interface API access; if granted, it can serve the dictation-style inputs with `dictionary_context` and `conversation` context, but the build must not depend on it.

**48-hour order of work (suggested)**
- Hours 0 to 6: push-to-talk capture, one STT call, one TTS call, end-to-end "speak, see the text, hear a reply" in Hindi.
- Hours 6 to 24: LLM intent plus read-back confirmation, one complete accessibility flow (for example a cab booking), the Android fallback path.
- Hours 24 to 40: a second flow (groceries with COD), slower TTS, misheard and retry button, Flow text-field path.
- Hours 40 to 48: demo video, Flow usage evidence, README, submission well before the 29 Nov cutoff.

### Gaps
- No head-to-head test of Saaras v4 against Scribe v2 Realtime on elderly Hinglish speech exists; the team should record 10 to 20 real requests from parents and compare before committing.
- End-to-end latency for the cascaded design on Indian mobile networks was not measured in any source found.
- Whether the Firebase AI Logic SDK supports the newest Live models (`gemini-3.8-live`, `gemini-3.1-flash-live-preview`) and manual activity control was not confirmed.
- Whether the hackathon's Round 2 rules require or reward Flow inside the product, rather than only in the build process, is not public.
