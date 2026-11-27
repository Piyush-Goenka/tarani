# Build stack for a voice-first Android co-helper whose LLM agent operates other apps (state as of 2026-11-28)

Method note: I pulled repo metadata (stars, license, language, last push, latest release) from the GitHub REST API on 2026-11-28 for every repo named below. I fetched primary docs directly wherever I could. The shared web-search budget ran out partway through the research, so a few items rest only on search-result summaries. Those are marked "(search summary)" and should be treated as secondary. Prices are USD per 1M tokens (input / output) unless stated otherwise. Build deadline context: November 30, 2026.

## 1. Which repos, SDKs, or apps to start from, and which run fully on the phone vs need a laptop with ADB

### Takeaway
Almost every strong open-source phone agent runs on a computer that drives the phone over ADB, so none of them gives a judge a single APK to install. That covers Mobilerun (formerly DroidRun), Minitap mobile-use, Open-AutoGLM, Midscene.js, mobile-mcp, and the other Android MCP servers. Only two open-source apps run the agent loop fully on the phone through the Accessibility Service:
- **Operit AI:** active, LGPL-3.0, large codebase.
- **Blurr/Panda:** no pushes since January 2026, personal-use-only license.

The realistic 48-hour path is a small custom Kotlin AccessibilityService agent that borrows patterns from these projects.

### Cited Findings

Comparison table (GitHub metadata pulled 2026-11-28):

| Project (repo) | Stars | License | Lang | Last push / latest release | Where the agent runs | Source |
|---|---|---|---|---|---|---|
| Mobilerun, formerly DroidRun (droidrun/mobilerun) | 10,136 | MIT | Python | push 2026-11-24; v0.7.4 on 2026-10-27 | Computer (ADB) driving the Portal APK, or hosted Mobilerun Cloud | [GitHub](https://github.com/droidrun/mobilerun) |
| Mobilerun Portal (droidrun/mobilerun-portal) | 420 | Not detected by GitHub (NOASSERTION); read LICENSE file | Kotlin | push 2026-11-24; v0.8.2 on 2026-11-06 | APK on the phone, but it only executes commands from an external client | [GitHub](https://github.com/droidrun/mobilerun-portal) |
| Minitap mobile-use (minitap-ai/mobile-use) | 3,425 | Apache-2.0 | Python | push 2026-11-15; v3.3.0 on 2026-01-12 | Computer + ADB (USB or Wi-Fi) | [GitHub](https://github.com/minitap-ai/mobile-use) |
| Open-AutoGLM (zai-org/Open-AutoGLM) | 26,692 | Apache-2.0 | Python | push 2026-03-06; no releases | Computer + ADB over USB + ADB Keyboard | [GitHub](https://github.com/zai-org/Open-AutoGLM) |
| Mobile-Agent family incl. v3 / v3.5 (X-PLUG/MobileAgent) | 9,412 | MIT | Python | push 2026-11-03; no releases | Research framework; connection mode not verified in this pass | [GitHub](https://github.com/X-PLUG/MobileAgent) |
| AppAgent (TencentQQGYLab/AppAgent) | 6,926 | MIT | Python | push 2025-03-19; no releases | Not verified; inactive for about 20 months | [GitHub](https://github.com/TencentQQGYLab/AppAgent) |
| UI-TARS (bytedance/UI-TARS) | 11,707 | Apache-2.0 | Python | ARCHIVED; last push 2026-01-27 | Archived, read-only | [GitHub](https://github.com/bytedance/UI-TARS) |
| UI-TARS-desktop (bytedance/UI-TARS-desktop) | 39,597 | Apache-2.0 | TypeScript | ARCHIVED; last release v0.3.1 on 2026-10-08 | Archived, read-only | [GitHub](https://github.com/bytedance/UI-TARS-desktop) |
| Midscene.js (web-infra-dev/midscene) | 15,797 | MIT | TypeScript | push 2026-11-27; v1.18.3 on 2026-11-27 | Computer + ADB (appium-adb bridge, scrcpy) | [GitHub](https://github.com/web-infra-dev/midscene) |
| mobile-mcp (mobile-next/mobile-mcp) | 10,944 | Apache-2.0 | TypeScript | push and release 1.0.20 on 2026-11-24 | Host computer (stdio or HTTP) + adb with USB debugging | [GitHub](https://github.com/mobile-next/mobile-mcp) |
| Android-MCP (CursorTouch/Android-MCP) | 942 | MIT | Python | push 2026-11-22; v0.3.0 on 2026-11-20 | MCP server on a host; mechanism not verified | [GitHub](https://github.com/CursorTouch/Android-MCP) |
| android-mcp-server (minhalvp/android-mcp-server) | 815 | Apache-2.0 | Python | push 2026-11-27; no releases | Host + adb (per repo description) | [GitHub](https://github.com/minhalvp/android-mcp-server) |
| DroidMind (hyperb1iss/droidmind) | 455 | Apache-2.0 | Python | push 2026-01-07; v0.4.0 on 2026-01-07 | MCP server; mechanism not verified | [GitHub](https://github.com/hyperb1iss/droidmind) |
| Blurr / Panda (Ayush0Chaudhary/blurr) | 1,002 | Custom "Personal Use License" (GitHub: NOASSERTION) | Kotlin | push 2026-01-13; no releases | Fully on the phone (Accessibility Service) | [GitHub](https://github.com/Ayush0Chaudhary/blurr) |
| Operit AI (AAswordman/Operit) | 9,888 | LGPL-3.0 | Kotlin | push 2026-11-18; v1.12.2 on 2026-09-18 | Fully on the phone (Accessibility, Shizuku, or Root) | [GitHub](https://github.com/AAswordman/Operit) |
| AgentCPM-GUI (OpenBMB/AgentCPM-GUI) | 1,432 | Apache-2.0 | Python | push 2026-01-11; no releases | On-device GUI agent model, not an app | [GitHub](https://github.com/OpenBMB/AgentCPM-GUI) |
| UI-Venus (inclusionAI/UI-Venus) | 1,083 | None detected | HTML | push 2026-10-28 | Screenshot-only GUI foundation model, not an app | [GitHub](https://github.com/inclusionAI/UI-Venus) |
| AndroidWorld (google-research/android_world) | 1,030 | Apache-2.0 | Python | push 2026-11-10 | Benchmark environment | [GitHub](https://github.com/google-research/android_world) |
| OpenClaw (openclaw/openclaw) | 395,351 | MIT | TypeScript | push 2026-11-27; v2026.11.10 on 2026-11-25 | General personal agent; ability to drive other Android apps not verified | [GitHub](https://github.com/openclaw/openclaw) |
| Shizuku (RikkaApps/Shizuku) | 34,866 | Apache-2.0 | Kotlin | push 2025-06-18; v13.6.0 on 2025-05-25 | Helper that gives apps ADB-level APIs | [GitHub](https://github.com/RikkaApps/Shizuku) |
| ADBKeyBoard (senzhk/ADBKeyBoard) | 2,004 | GPL-2.0 | Java | push 2026-08-09; v2.5-dev on 2026-04-23 | IME used by ADB-driven agents for Unicode text input | [GitHub](https://github.com/senzhk/ADBKeyBoard) |

**Mobilerun (DroidRun)**
- On 2026-11-28, a GitHub API request for `droidrun/droidrun` resolved to `droidrun/mobilerun`, so the repo has been renamed. The README uses both names. ([GitHub](https://github.com/droidrun/mobilerun))
- The README positions the framework as the option to "run the agent on your machine", with ADB as one way to connect Android devices. ([GitHub](https://github.com/droidrun/mobilerun))
- `mobilerun setup` "installs the Mobilerun Portal app, enables its accessibility service, and prepares the device for local control". ([GitHub](https://github.com/droidrun/mobilerun))
- Install: `uv tool install mobilerun`, with `"mobilerun[anthropic]"` for Claude. ([GitHub](https://github.com/droidrun/mobilerun))
- Providers: OpenAI, Anthropic, Gemini, xAI, Ollama, DeepSeek, OpenRouter, MiniMax, and OpenAI-compatible endpoints. ([GitHub](https://github.com/droidrun/mobilerun))
- Mobilerun Cloud offers hosted Android and iOS phones. ([GitHub](https://github.com/droidrun/mobilerun))
- The README says a separate "mobile-harness" skill "scores 100% on AndroidWorld" and shows a "Benchmark 91.4%" badge. It does not say which model produced either number. ([GitHub](https://github.com/droidrun/mobilerun))

**Mobilerun Portal**
- Described as "an Android accessibility service that provides real-time visual feedback and data collection for UI elements". ([GitHub](https://github.com/droidrun/mobilerun-portal))
- It exposes UI trees, screenshots, gestures, app launching, and device state. Text input goes through the "Mobilerun Keyboard". ([GitHub](https://github.com/droidrun/mobilerun-portal))
- Transports: a local HTTP server (default port 8080), WebSocket JSON-RPC (8081), a ContentProvider, and a device-initiated reverse WebSocket "used by Mobilerun Cloud". It also offers WebRTC streaming and notification event streaming. ([GitHub](https://github.com/droidrun/mobilerun-portal))
- Minimum API 26. A signed APK ships in GitHub Releases. No on-device agent is documented. ([GitHub](https://github.com/droidrun/mobilerun-portal))

**Minitap mobile-use and its AndroidWorld paper**
- mobile-use runs from a computer. Android connects over ADB, either USB or Wi-Fi on port 5555. Physical iOS devices are not supported. ([GitHub](https://github.com/minitap-ai/mobile-use))
- Recommended models are `MiniMax-M2.7` and `claude-sonnet-4-6`, with Haiku 4.5 as the cheaper option. It claims to be "the first to have completed 100% of the AndroidWorld benchmark". ([GitHub](https://github.com/minitap-ai/mobile-use))
- Paper: arXiv 2602.07787v2, dated 16 Nov 2026, by Minitap with Thoughtworks, Columbia, and NYU co-authors. It uses five LLM roles (Planner, Orchestrator, Contextor, Cortex, Executor). ([arXiv](https://arxiv.org/html/2602.07787))
- Results on 116 tasks: pass@3 100.0% and mean success 98.0%. ([arXiv](https://arxiv.org/html/2602.07787))
- Downgrading the decision agent (Cortex) to Qwen3-VL-8B dropped success to 10.0%. Gemini 3.1 Pro Preview was the frontier model. ([arXiv](https://arxiv.org/html/2602.07787))
- Cost was about $1.32 per task. Median wall-clock time was 281 s per task, against 137 s for a single-agent baseline. ([arXiv](https://arxiv.org/html/2602.07787))

**Open-AutoGLM**
- Requires a computer with ADB and a USB cable, plus ADB Keyboard for text input. Android 7.0 or later. ([GitHub](https://github.com/zai-org/Open-AutoGLM))
- Models: AutoGLM-Phone-9B ("optimized for Chinese mobile apps") and AutoGLM-Phone-9B-Multilingual. ([GitHub](https://github.com/zai-org/Open-AutoGLM))
- Hosted options: Zhipu BigModel (model `autoglm-phone`, base `https://open.bigmodel.cn/api/paas/v4`) and ModelScope (`ZhipuAI/AutoGLM-Phone-9B`). Self-hosting needs an NVIDIA GPU with 24 GB+ VRAM and a roughly 20 GB download. ([GitHub](https://github.com/zai-org/Open-AutoGLM))
- Supports 50+ mainstream Chinese apps. Safety features: sensitive-operation confirmation, human takeover, and automatic takeover when payment or banking pages screenshot black. ([GitHub](https://github.com/zai-org/Open-AutoGLM))

**Midscene.js and mobile-mcp**
- Midscene supports Android "Devices and emulators through ADB" via appium-adb and scrcpy, iOS via WebDriverAgent, and HarmonyOS via HDC. ([GitHub](https://github.com/web-infra-dev/midscene))
- Midscene supports GPT, Qwen, Doubao Seed, DeepSeek, Gemini, and Kimi. Its benchmark runs used Gemini-3.5-Flash, Gemini-3.6-Flash, and Doubao Seed 2.1 Turbo. ([GitHub](https://github.com/web-infra-dev/midscene))
- mobile-mcp runs locally on the host or against Mobile Next Cloud. Real devices need adb with USB debugging enabled and authorized. ([GitHub](https://github.com/mobile-next/mobile-mcp))
- It "drives apps from the native accessibility tree", "falling back to screenshots + coordinates only when needed". Requires Node.js 20+. ([GitHub](https://github.com/mobile-next/mobile-mcp))

**Blurr / Panda**
- Described as a "proactive, on-device AI agent for Android" that uses the Accessibility Service to see and control the screen. ([GitHub](https://github.com/Ayush0Chaudhary/blurr))
- Uses Gemini API keys placed in `local.properties` (more keys improve speed). Voice output uses Google Cloud Chirp voices. ([GitHub](https://github.com/Ayush0Chaudhary/blurr))
- Has a Google Play badge for `com.blurr.voice`. Status: "Project Status: WIP", with memory turned off. ([GitHub](https://github.com/Ayush0Chaudhary/blurr))
- License: personal, educational, and non-commercial use is free; commercial use needs a separate license. ([GitHub](https://github.com/Ayush0Chaudhary/blurr))

**Operit AI**
- Automates apps "through Accessibility, ADB-level debugging access provided by Shizuku, or Root". Each tool can be set to Allow, Ask every time, or Deny, and the default is ask. ([GitHub](https://github.com/AAswordman/Operit))
- Models: cloud (OpenAI, Anthropic, Gemini, and compatible services) or local (MNN, GGUF via llama.cpp, Ollama, LM Studio). ([GitHub](https://github.com/AAswordman/Operit))
- Voice: local STT (Chinese and English) or cloud STT (OpenAI, Deepgram). TTS through system TTS, VITS, or cloud services. Supports continuous voice conversation and background wake-up. ([GitHub](https://github.com/AAswordman/Operit))
- Supports MCP. Installed as an APK from GitHub Releases. Requires Android 8.0+ on ARM64 only. ([GitHub](https://github.com/AAswordman/Operit))
- UI languages: Chinese, English, Korean, Spanish, Malay, Indonesian, Brazilian Portuguese, Romanian. ([GitHub](https://github.com/AAswordman/Operit))

**GUI-Owl-1.5 / Mobile-Agent-v3.5 (Alibaba Tongyi)**
- Built on Qwen3-VL in 2B, 4B, 8B, 32B, and 235B sizes, each with instruct and thinking variants. ([arXiv 2602.16855](https://arxiv.org/html/2602.16855); [HF model card](https://huggingface.co/mPLUG/GUI-Owl-1.5-8B-Instruct)) (search summary)
- AndroidWorld: 71.6 for the top model (8B-Thinking). Instruct variants score about 67.9 (2B), 69.8 (4B), 69.0 (8B), and 69.4 (32B). ([arXiv 2602.16855](https://arxiv.org/html/2602.16855); [HF model card](https://huggingface.co/mPLUG/GUI-Owl-1.5-8B-Instruct)) (search summary)
- The earlier GUI-Owl-7B scored 66.4 alone and 73.3 with the Mobile-Agent-v3 framework. ([arXiv 2508.15144](https://arxiv.org/html/2508.15144v1)) (search summary)

**AndroidWorld leaderboard snapshot of 2026-11-09**
As reproduced in the Minitap paper, these are "community-submitted, self-reported results", mostly from single trials ([arXiv](https://arxiv.org/html/2602.07787)):
- **100%:** FluizAI, Kirk Engine, MobileRun, AGI-0, agent-qa (Vostride). AGI-0's own report gives 97.4%, and a leaderboard note says its models were trained on AndroidWorld tasks.
- **99.1%:** Artemis.
- **97.4%:** MobileUse Agent, Finalrun.
- **94.8%:** askui AndroidVisionAgent, AutoDevice.
- **93.1%:** Midscene.js.
- **End-to-end models:** AutoGLM-Mobile (9B) 80.2%, MAI-UI (235B) 76.7%, Gemini 2.5 Computer Use 69.7%.
- **Human baseline:** 80.0%.

Aggregators conflict. BenchLM (dated Nov 21, 2026) lists vendor-reported Alibaba models on top, led by Qwen3.8-Omni-Flash at 87.1% ([BenchLM](https://benchlm.ai/benchmarks/androidworld), search summary). BenchmarkList's 2026-05-27 snapshot has a top entry of 97.4% ([BenchmarkList](https://benchmarklist.com/benchmarks/androidworld/), search summary).

**Google's own Gemini app automation (the incumbent judges may compare against)**
- Announced Feb 25, 2026 as a beta. Gemini runs the app "in a secure, virtual window on your phone". Users follow progress through notifications and can view, take over, or stop the task. ([Google blog](https://blog.google/innovation-and-ai/products/gemini-app/android-multi-step-tasks/))
- Initially Pixel 10 series and Galaxy S26 series, in the US and Korea. ([Google blog](https://blog.google/innovation-and-ai/products/gemini-app/android-multi-step-tasks/))
- US/Korea launch apps reportedly included Uber, Lyft, DoorDash, Grubhub, Instacart, and Starbucks. ([TechCrunch](https://techcrunch.com/2026/02/25/gemini-can-now-automate-some-multi-step-tasks-on-android)) (search summary)
- November 2026 reports say app automation is expanding to India, the UK, and Japan. A leaked target list reportedly includes Zomato, Blinkit, Rapido, BookMyShow, and ixigo, but this is not confirmed by Google. ([Android Authority](https://androidauthority.com/google-gemini-task-automation-target-apps-list-3734443), search summary; the direct fetch returned 403)

### Inferences
- **Standalone APK candidates:** only Operit and Blurr run the agent on the phone. Everything else assumes a laptop with ADB or a vendor cloud. Mobilerun Portal is an APK, but it is a remote-control endpoint, not an agent.
- **Recommended path:** write a minimal custom agent of roughly 1,000 to 2,000 lines of Kotlin. Borrow ideas rather than code:
  - mobile-mcp's "accessibility tree first, screenshot fallback" strategy;
  - Portal's element-highlight overlay, for visible "the agent is doing this" feedback;
  - Operit's per-tool Allow/Ask/Deny consent model.
- **Licensing:** don't copy Portal code until its LICENSE is read (GitHub could not detect one). Avoid Blurr code if prizes or commercialization are in play.
- **Forking Operit:** possible, since LGPL-3.0 keeps the fork open-source. But it is a large, Chinese-first codebase with no Hindi UI listed. Adapting it in 48 hours is risky, so treat it as a reference app, not a base.
- **Hybrid no-laptop option:** Portal's reverse WebSocket lets the phone dial out to a host. A team-run cloud agent could therefore drive a judge's phone without ADB, which would be a credible fallback if the on-device loop fails. Whether the open-source framework supports a self-hosted reverse endpoint is not documented (see Gaps).
- **Speed expectations:** the leaderboard leaders are host-side, multi-agent, frontier-model systems taking minutes per task (281 s median for Minitap). A 48-hour on-device build will not match them on breadth. Scope the demo to 2 to 3 rehearsed flows and cut steps with deep links (Section 4).
- **Differentiation:** Gemini's own app automation is reportedly coming to India on flagship phones. The pitch should rest on what Gemini lacks for this audience: Hindi/Hinglish voice-first UX for elders, explicit spoken consent, a COD-only rule, and a family audit trail. Raw automation is not a differentiator.
- **Abandoned or archived:** UI-TARS and UI-TARS-desktop (archived), AppAgent (no pushes since March 2025), Open-AutoGLM (none since March 2026), Blurr (none since January 2026), Shizuku (none since June 2025).

### Gaps
- I did not verify the device-connection mode of Mobile-Agent-v3.5, AppAgent, CursorTouch Android-MCP, or DroidMind.
- I did not read the Mobilerun Portal LICENSE file.
- I did not verify whether OpenClaw's Android companion can operate other apps.
- I found no pricing or terms for Mobilerun Cloud.
- I did not confirm whether open-source Mobilerun can target a self-hosted reverse-WebSocket endpoint.
- No source independently re-runs the AndroidWorld leaderboard claims.

## 2. Android mechanics, platform policy, and technical limits that could break the demo

### Takeaway
An AccessibilityService can do everything the agent needs on-device:
- read the node tree;
- click, type, and scroll through node actions or `dispatchGesture`;
- run global Back and Home;
- take screenshots with `takeScreenshot` on Android 11+.

Three constraints shape the build:
- A sideloaded APK must get past Android 13+ "restricted settings".
- It cannot ship on Google Play, because Play explicitly bans using the Accessibility API to "autonomously initiate, plan, and execute actions".
- It will be partly blind on sensitive screens (FLAG_SECURE windows, and views marked `accessibilityDataSensitive` or `filterTouchesWhenObscured`), so login and payment steps need a human handoff.

### Cited Findings

**Mechanics (official docs)**
- **Service config:** `canRetrieveWindowContent="true"` to inspect the UI hierarchy, `canPerformGestures="true"` to dispatch taps and swipes, and `accessibilityEventTypes` (`typeAllMask` is "resource intensive"). The service must be protected by `BIND_ACCESSIBILITY_SERVICE`. ([Android guide](https://developer.android.com/guide/topics/ui/accessibility/service))
- **Reading and acting:** the UI is read as `AccessibilityNodeInfo` objects from `event.source` or `rootInActiveWindow`. Actions use `performAction(ACTION_CLICK)` and `performGlobalAction(GLOBAL_ACTION_BACK)`. Gestures use `dispatchGesture` with a `Path` inside a `GestureDescription`. ([Android guide](https://developer.android.com/guide/topics/ui/accessibility/service))
- **Google's caution:** "Only build an accessibility service if you are creating a general-purpose assistive tool." ([Android guide](https://developer.android.com/guide/topics/ui/accessibility/service))
- **Global actions:** BACK, HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, TAKE_SCREENSHOT, LOCK_SCREEN, DISMISS_NOTIFICATION_SHADE, and others. Window content can be retrieved with `getSource()`, `findFocus()`, `getWindows()`, or `getRootInActiveWindow()`. ([AccessibilityService reference](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService))
- **Screenshots:** `TakeScreenshotCallback` was "Added in API level 30" ([reference](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService.TakeScreenshotCallback)). Screenshot errors include ([reference](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)):
  - `ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT`: "too little time has elapsed since the last screenshot", which means calls are rate-limited;
  - `ERROR_TAKE_SCREENSHOT_SECURE_WINDOW`: "the window contains secure content".
- **FLAG_SECURE link:** AOSP ties `ERROR_TAKE_SCREENSHOT_SECURE_WINDOW` (value 6) to `FLAG_SECURE`. ([AOSP mirror commit](https://gitlab.e.foundation/e/os/android_frameworks_base/-/commit/9650e7a388aad2000549cdcdf61ceffd2c663371)) (search summary)
- **MediaProjection (the alternative capture path):**
  - consent is required before every session, and on Android 14+ reusing the consent intent or calling `createVirtualDisplay()` twice throws `SecurityException`;
  - Android 14 requires the `mediaProjection` foreground-service type;
  - Android 14 lets the user share a single app instead of the whole screen;
  - Android 15 QPR1 shows a prominent status-bar chip, and projection stops automatically when the screen locks. ([MediaProjection guide](https://developer.android.com/media/grow/media-projection))
- **Overlays:** since Android 12, touches that pass through an overlay obscuring another app are blocked ("Untrusted touch due to occlusion"). Accessibility windows (`TYPE_ACCESSIBILITY_OVERLAY`) count as trusted. "Windows of type `TYPE_APPLICATION_OVERLAY` aren't trusted" unless they are invisible, fully transparent, or at combined opacity of 0.8 or less. ([Android 12 behavior changes](https://developer.android.com/about/versions/12/behavior-changes-all))
- **Shizuku:** on Android 11+ it can start through wireless debugging with no computer (one-time pairing). "The startup steps need to be performed again after each reboot." OEM caveats ([Shizuku guide](https://shizuku.rikka.app/guide/setup/)):
  - MIUI needs "USB debugging (Security options)";
  - ColorOS needs "Permission monitoring" turned off.

**Policy**
- **Google Play rules** ([Play Console Help](https://support.google.com/googleplay/android-developer/answer/10964491?hl=en)):
  - "Any use of the Accessibility API that enables an app to autonomously initiate, plan, and execute actions or decisions is strictly prohibited."
  - "Deterministic, rule-based automation" following "a static, human-defined script" is allowed.
  - `isAccessibilityTool` is only for "services that are designed to help people with disabilities", and "automation tools, assistants" do not qualify.
  - Non-tool apps need an in-app prominent disclosure with affirmative consent ("tap to accept") and a Play Console accessibility declaration.
- **Policy timeline:** Google's October 30, 2025 policy announcement framed the change as clarifying and reinforcing existing rules ([Play announcement](https://support.google.com/googleplay/android-developer/answer/16550159?hl=en), search summary). A third-party summary says the updated policy took effect January 28, 2026 ([myappmonitor](https://myappmonitor.com/blog/google-play-accessibility-services-policy-update), search summary, unverified).
- **`accessibilityDataSensitive`** ([Android Developers Blog, 11 Dec 2025](https://developer.android.com/blog/posts/enhancing-android-security-stop-malware-from-snooping-on-your-app-data)):
  - Framed for Android 16. When an app sets it, "any app requesting accessibility permission that hasn't explicitly declared itself as a legitimate accessibility tool (isAccessibilityTool=true) is denied access to that view", which blocks reading the data "or performing interactions on it".
  - Views using `setFilterTouchesWhenObscured(true)` "are automatically treated as sensitive data for accessibility".
  - Google recommends using it on "login pages, payment flows".
  - A non-tool app that sets `isAccessibilityTool=true` is rejected by Play and blocked by Play Protect.
  - Microsoft's .NET binding docs list the attribute from API 34. ([Microsoft Learn](https://learn.microsoft.com/dotnet/api/android.views.view.isaccessibilitydatasensitive)) (search summary)
- **Restricted settings, Android 13:** sideloaded apps are blocked from enabling accessibility and notification-listener services until the user taps "Allow restricted settings" in the app's info page (three-dot menu). The option only appears after a first blocked attempt. ([Esper](https://www.esper.io/blog/android-13-sideloading-restriction-harder-malware-abuse-accessibility-apis); [ESET KB](https://support.eset.com/en/kb8366-accessibility-restriction-on-android-13-for-apps-installed-from-apk-file)) (search summary)
- **Restricted settings, Android 15:** the list of restricted permissions grew, the CDD requires restricted settings on by default, and Enhanced Confirmation Mode was added. ([Android Authority](https://www.androidauthority.com/android-15-enhanced-confirmation-mode-3436697); [9to5Google](https://9to5google.com/2024/09/12/android-15-sideloaded-apps-restrictions/)) (search summary)
- **Restricted settings, Android 16:** beta code blocks enabling accessibility during an active phone call. This is a beta-era finding. ([Android Authority](https://androidauthority.com/android-16-phone-call-protections-3526068)) (search summary)
- **Android 17 Advanced Protection Mode:** "In Android 17, enabling Advanced Protection automatically restricts AccessibilityService access exclusively to verified applications categorized as Accessibility Tools". It is a setting the user turns on, not a default ([The Hacker News, Oct 2, 2026](https://thehackernews.com/2026/10/android-17-advanced-protection-locks.html)). Other reports say existing grants are revoked and cannot be re-granted while it is on, with apps showing "Restricted by Advanced Protection" ([Android Authority](https://www.androidauthority.com/android-17-beta-2-advanced-protection-mode-accessibility-apps-3648860); [Malwarebytes](https://www.malwarebytes.com/blog/mobile/2026/03/google-cracks-down-on-android-apps-abusing-accessibility)) (search summary).
- **Android developer verification** ([Android Developers Blog, 19 Nov 2026](https://developer.android.com/blog/posts/android-developer-verification-2027)):
  - went live September 30, 2026 for participating stores in Brazil, Indonesia, Singapore, and Thailand;
  - the "global rollout will begin in January 2027" and will gradually cover "all installation sources on certified Android devices";
  - students can use limited-distribution accounts (no fee or government ID, up to 50 authorized devices);
  - an "advanced flow" lets experienced users install unregistered apps.
- **Official agent APIs** (Android Dev Summit, 28 Oct 2026) ([Android Developers Blog](https://developer.android.com/blog/posts/build-it-your-way-a-next-era-of-android-development)):
  - AppFunctions, described as "Android's unified tool calling layer" and exposed through "Android MCP", is now in beta;
  - a Connected Apps Platform preview lets apps expose services when Gemini is the system agent;
  - an ML Kit Agentic API on Gemini Nano 4 is in alpha.

**How existing agents cope with sensitive screens**
- **Open-AutoGLM:** black screenshots on payment or banking pages trigger automatic human-takeover requests, and its API has `confirmation_callback` and `takeover_callback` hooks. ([GitHub](https://github.com/zai-org/Open-AutoGLM))
- **Operit:** each tool can be set to Allow, Ask every time, or Deny. ([GitHub](https://github.com/AAswordman/Operit))
- **Gemini app automation:** the app runs in a virtual window, and the user can view, take over, or stop. ([Google blog](https://blog.google/innovation-and-ai/products/gemini-app/android-multi-step-tasks/))
- **Gemini computer-use API:** returns a `safety_decision` that may be `require_confirmation`, with built-in categories such as `FINANCIAL_TRANSACTIONS`. ([AI Studio docs](https://aistudio.google.com/docs/computer-use))

**Banking and UPI apps**
- I found no source confirming that Indian banking or UPI apps refuse to run while an accessibility service is enabled.
- One report describes "GhostBat" malware abusing accessibility to capture PIN-like input in Google Pay, PhonePe, Paytm, BHIM, and SBI UPI. That gives those apps a motive to defend against accessibility services. ([cybersecuritynews](https://cybersecuritynews.com/?p=167595)) (search summary)

### Inferences
- **Build approach:** tree-first and on-device, with `minSdk 30` so `takeScreenshot` is always available and MediaProjection is never needed. MediaProjection adds a consent dialog per session, a status-bar chip, and auto-stop on lock, all bad for a live demo.
- **Floating mic button:** implement it as a `TYPE_ACCESSIBILITY_OVERLAY` window owned by the accessibility service. It needs no SYSTEM_ALERT_WINDOW permission and counts as a trusted window for touches. Collapse it to a small edge pill while the agent taps inside other apps, so it never sits over the target button.
- **Expect blindness at checkout and login:** where target apps use FLAG_SECURE, `accessibilityDataSensitive`, or `filterTouchesWhenObscured`, design the flow so the agent stops on the final screen and the elder taps the final button (or confirms by voice) when actions are blocked. The COD-only rule helps here: it avoids UPI PIN and bank screens entirely.
- **No Play Store:** sideload the APK. Do not set `isAccessibilityTool=true`, which is a Play Protect block risk and a policy violation.
- **Judge onboarding wizard:**
  - "tap Enable" (it will be blocked);
  - App info, three-dot menu, "Allow restricted settings";
  - Accessibility, enable the service;
  - Alarms and reminders permission;
  - battery "Unrestricted";
  - do not attempt enabling during a phone call (Android 16+).
- **Test devices:** at least one Xiaomi/Redmi and one Samsung (both common in India), plus an Oppo/Vivo/realme if possible.
- **Advanced Protection:** opt-in, so probably rare on a judge's phone, but it fully disables the app. Keep a pre-configured demo phone ready.
- **Developer verification:** global enforcement starts January 2027, so a November 30, 2026 sideload in India should not be blocked. If judging or usage runs into 2027, register the package (Google says under ten minutes) or use a limited-distribution account.
- **Long-term compliant path:** AppFunctions / Android MCP / Connected Apps (target apps expose functions), or deterministic rule-based flows. The autonomous-agent-over-accessibility design is fine for a sideloaded hackathon demo but not for Play distribution.

### Gaps
- The exact minimum interval behind `ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT` was not confirmed (the reference page was truncated before the method details).
- I did not confirm whether `adb install`, or a session-based installer such as an app store or Firebase App Distribution, avoids the restricted-settings block.
- I did not confirm whether `dispatchGesture` taps reach `filterTouchesWhenObscured` views while an accessibility overlay is on screen.
- I did not test whether Uber, Ola, Rapido, Blinkit, Zepto, or Instamart mark checkout or payment views as sensitive or FLAG_SECURE. Test on day 1.
- I did not research Play Protect warnings for sideloaded apps that request accessibility.
- How Android 15's Enhanced Confirmation Mode treats legitimate sideloaded apps is unclear.
- I found no source on how Indian banking or UPI apps react to an enabled third-party accessibility service.

## 3. Which LLMs or VLMs work best for mobile GUI control, and what they cost

### Takeaway
For an on-device loop that sends the accessibility tree as text, with screenshots only occasionally, the best value in late November 2026 is **Gemini 3.8 Flash**:
- it has a free tier;
- it costs $0.75 / $3.75 until Dec 31, 2026, doubling Jan 1, 2027;
- it is listed for Gemini's computer-use tool, which has a native `environment: "mobile"` action set.

**Claude Sonnet 5.5** (`claude-sonnet-5-5`, $2 / $10, `computer_toolset_20260801`) is the stronger paid fallback, and **Claude Haiku 5.5** ($0.10 / $0.50) suits cheap intent parsing and summaries. OpenAI's computer tool (`gpt-6.2-sol`, $2 / $10) has no mobile environment. Open phone models top out around 70 to 80% on AndroidWorld end to end and need large GPUs to self-host: AutoGLM-Phone-9B (listed as AutoGLM-Mobile 9B at 80.2%) and GUI-Owl-1.5 (71.6%).

### Cited Findings

**Anthropic Claude**
- Model IDs and prices: Opus 5.5 `claude-opus-5-5` $4 / $20; Sonnet 5.5 `claude-sonnet-5-5` $2 / $10 (cache reads $0.10); Haiku 5.5 `claude-haiku-5-5` $0.10 / $0.50 for prompts up to 100K tokens ($0.50 / $2.50 beyond); all 1M context. ([Anthropic pricing](https://platform.claude.com/docs/en/about-claude/pricing); figures from the bundled claude-api skill model table cached 2026-11-03, not re-fetched)
- "Claude Fable 5.2, Claude Mythos 5.2, Claude Opus 5.5, Claude Sonnet 5.5, and Claude Haiku 5.5 support computer use through the `computer_toolset_20260801` toolset". ([Claude computer use docs](https://platform.claude.com/docs/en/agents-and-tools/tool-use/computer-use-tool))
- The toolset has 17 members: screenshot, zoom, left_click, type, key, scroll, wait, drag, and others. Screenshots cost "roughly 1,000-1,800 input tokens each". ([Claude computer use docs](https://platform.claude.com/docs/en/agents-and-tools/tool-use/computer-use-tool))
- Toolset models accept up to 2,576 px on the long edge and about 3.75 MP. Oversized images are rejected, not downscaled. 1280x720 is the suggested baseline when accuracy is poor. Batching actions saves round trips. ([Claude computer use docs](https://platform.claude.com/docs/en/agents-and-tools/tool-use/computer-use-tool))
- On the Claude API, Opus 5.5 and Sonnet 5.5 reject the older `computer_20251124` tool with a 400 error. ([Claude computer use docs](https://platform.claude.com/docs/en/agents-and-tools/tool-use/computer-use-tool); claude-api skill)
- API behavior to plan around (claude-api skill; [models overview](https://platform.claude.com/docs/en/about-claude/models/overview)):
  - Opus 5.5 thinking cannot be disabled and effort defaults to `medium`;
  - forced `tool_choice` (`any` or `tool`) returns a 400 on Opus 5.5 and Sonnet 5.5;
  - Sonnet 5.5 turns thinking off with `thinking: {type: "between_tools"}` at effort `high` or below;
  - Haiku 5.5 has no server-side refusal fallback;
  - Opus 5.5 fast mode costs $8 / $40.

**Google Gemini**
- Computer-use model IDs: `gemini-4-carbon`, `gemini-4-argon`, `gemini-4-neon`, `gemini-4-hydrogen`, `gemini-3.8-flash`, `gemini-3.5-flash-lite`, and `gemini-3-flash-preview` (the only one marked "Preview"). ([AI Studio computer use](https://aistudio.google.com/docs/computer-use))
- The docs describe a mobile environment (`environment: "mobile"`) with "Android-optimized environment actions": `open_app` (app_name), `click`, `list_apps`, `wait`, `go_back`, `type`, `drag_and_drop`, `long_press`, `press_key`, `take_screenshot`. ([AI Studio computer use](https://aistudio.google.com/docs/computer-use))
- Safety: `safety_decision` may come back as `require_confirmation`, in which case the client prompts the user and returns `safety_acknowledgement`. Policy categories include `FINANCIAL_TRANSACTIONS`, `ACCOUNT_CREATION`, and `LEGAL_TERMS_AND_AGREEMENTS`. Prompt-injection detection is opt-in. ([AI Studio computer use](https://aistudio.google.com/docs/computer-use))

Gemini prices, Standard tier ([AI Studio pricing](https://aistudio.google.com/docs/pricing)):

| Model | Free tier | Paid input / output |
|---|---|---|
| `gemini-3.8-flash` | Yes | $0.75 / $3.75 through Dec 31, 2026; $1.50 / $7.50 from Jan 1, 2027 |
| `gemini-3.6-flash` | Yes | $0.75 / $3.75 through Dec 31, 2026; $1.50 / $7.50 from Jan 1, 2027 |
| `gemini-3.5-flash-lite` | Yes | $0.30 / $2.50 |
| `gemini-3.1-flash-lite` | Yes | $0.25 / $1.50 |
| `gemini-3-flash-preview` | Yes | $0.50 / $3.00 |
| `gemini-4-hydrogen` | Yes ("free tier data may be used to improve products") | $1.50 / $7.50 |
| `gemini-4-neon` | No | $3 / $15 |
| `gemini-4-carbon`, `gemini-4-argon` | No | $2 / $10 through Nov 30, 2026; $4 / $20 from Dec 1, 2026 |

- On Dec 1, 2026, "Gemini 2.5 Pro requests route to Gemini 3.8 Flash, and Gemini 2.5 Flash requests route to Gemini 3.5 Flash-Lite". ([AI Studio pricing](https://aistudio.google.com/docs/pricing))
- The rate-limits page does not list free-tier RPM/RPD for these Flash models. Tier 1 requires linking an active billing account, upgrades "typically take effect instantly", and Tier 1 has "a $10 spend-based limit per 10 minutes". ([AI Studio rate limits](https://aistudio.google.com/docs/rate-limits))
- Firebase AI Logic has Kotlin/Java Android SDKs. It calls Gemini through a proxy so "your Gemini API key stays on the server", supports App Check and function calling, and can use the Gemini Developer API free tier. Computer use is not mentioned. ([Firebase AI Logic](https://firebase.google.com/docs/ai-logic))
- Third-party pages disagree with the official model names (one says "Gemini 3.7 Flash"). Rely on the official pricing page. ([simular.ai](https://www.simular.ai/alternatives/gemini-computer-use-alternatives); [datastudios](https://www.datastudios.org/post/gemini-api-computer-use-generally-available-interactions-generatecontent)) (search summary)

**OpenAI**
- The computer tool (`tools=[{"type": "computer"}]`) is shown with `gpt-6.2-sol`. Actions are `click`, `double_click`, `drag`, `move`, `scroll`, `keypress`, `type`, `wait`, `screenshot`. Mac, Windows, Ubuntu, and Android/mobile are not named as supported targets. "Screenshots count as image input." ([OpenAI computer use guide](https://developers.openai.com/api/docs/guides/tools-computer-use))
- Prices: `gpt-6.2-sol` $2 / $10 (cached $0.10); `gpt-6.2-astra` $8 / $40; `gpt-6-astra` $10 / $50; `gpt-5.5` $5 / $30; `gpt-5.4-mini` $0.75 / $4.50; `gpt-5-mini` $0.25 / $2.00; `gpt-5-nano` $0.05 / $0.40. No general free tier for models. ([OpenAI pricing](https://developers.openai.com/api/docs/pricing))

**Open or Chinese-hosted models**
- AutoGLM-Phone-9B and its Multilingual variant: open weights on Hugging Face and ModelScope; hosted as `autoglm-phone` on BigModel; self-hosting needs 24 GB+ VRAM. ([GitHub](https://github.com/zai-org/Open-AutoGLM))
- On the leaderboard snapshot: "AutoGLM-Mobile (9B)" 80.2%, "MAI-UI (235B)" 76.7%, "Gemini 2.5 Computer Use" 69.7%. ([arXiv](https://arxiv.org/html/2602.07787))
- GUI-Owl-1.5 (2B to 235B, built on Qwen3-VL) reaches 71.6 on AndroidWorld. ([arXiv 2602.16855](https://arxiv.org/html/2602.16855)) (search summary)
- Alibaba Model Studio lists `qwen4-max`, `qwen3.7-plus`, `qwen3.8-omni-flash`, and `kimi-k3` as visual-understanding models, with no prices shown on that page ([Alibaba Cloud Model Studio](https://www.alibabacloud.com/help/en/model-studio/models)). Alibaba reports 87.1% for Qwen3.8-Omni-Flash ([BenchLM](https://benchlm.ai/benchmarks/androidworld)) (search summary).
- Both UI-TARS repos are archived. ([GitHub](https://github.com/bytedance/UI-TARS))

**Evidence about model role and cost**
- The decision step needs a frontier model: replacing only the Cortex with Qwen3-VL-8B dropped success to 10.0%, while downgrading the other roles caused "no significant drop". ([arXiv](https://arxiv.org/html/2602.07787))
- That system cost about $1.32 per AndroidWorld task, with a 281 s median. ([arXiv](https://arxiv.org/html/2602.07787))

### Inferences

**Rough cost per demo task.** Assumptions (mine): 12 agent steps; about 6,000 input tokens per step (tree, instructions, and short history); about 300 output tokens per step; no caching. That gives roughly 72K input and 3.6K output tokens per task:

| Model | Approx. cost per task |
|---|---|
| Gemini 3.8 Flash | about $0.07 (about $0.14 after Jan 1, 2027); $0 on the free tier |
| Gemini 3.5 Flash-Lite | about $0.03 |
| Claude Haiku 5.5 | about $0.01 |
| Claude Sonnet 5.5 | about $0.18 |
| GPT-6.2 Sol | about $0.18 |
| Claude Opus 5.5 | about $0.36, more with always-on thinking |

Adding one Claude screenshot per step (about 1,500 tokens) adds about $0.04 per task on Sonnet 5.5. 200 rehearsal runs come to roughly $36 on Sonnet 5.5, $14 on paid Gemini 3.8 Flash, and $2 on Haiku 5.5.

- **Tool design:** use function-calling over the accessibility tree (custom tools such as `tap(node_id)`, `type(node_id, text)`, `scroll(dir)`, `back()`, `open_app(pkg)`, `open_url(url)`, `ask_user(question)`, `done(summary)`). This is cheaper and faster than pixel-only computer use, and it also works with Haiku and Flash-Lite. Switch to screenshot mode (Gemini's mobile environment, or Claude's toolset) only when the tree is empty or opaque, such as custom-drawn canvases, some WebViews, or maps.
- **Mapping Claude's desktop toolset to Android:** `left_click` becomes a `dispatchGesture` tap, `scroll` a swipe, and `key` the global Back/Home actions. Gemini's mobile action set (`open_app`, `go_back`, `long_press`) maps to Android directly, so it needs less glue code.
- **Routing:** a cheap model (Haiku 5.5 or Flash-Lite) parses intent and writes the Hindi/Hinglish reply text. A mid model (Gemini 3.8 Flash or Sonnet 5.5) makes the per-step decisions. A frontier model (Opus 5.5 or Gemini 4) is used only for recovery when steps fail repeatedly, which matches Minitap's finding that only the decision role needs frontier quality.
- **Pin current model IDs:** older Gemini 2.5 IDs, common in older tutorials and forks, get silently rerouted from Dec 1, 2026, which could change behavior between rehearsal and judging.
- **Free-tier privacy:** Gemini free-tier data "may be used to improve products". The screens will contain elders' addresses and phone numbers, so use a paid key after the demo.
- **Never ship provider keys inside the APK.** Use Firebase AI Logic for Gemini, or a one-file proxy (for example a Supabase Edge Function) for Claude or Gemini.
- **Free options for students:** Gemini's free tier is the only $0 path I confirmed. Claude and OpenAI need prepaid credits (see Gaps).

### Gaps
- No source gave per-step latency for Gemini 3.8 Flash, Sonnet 5.5, Haiku 5.5, or GPT-6.2 Sol on phone-control steps. Measure it on day 1.
- Free-tier RPM/RPD for Gemini 3.8 Flash and the other free models were not on the official rate-limits page.
- Hosted pricing for AutoGLM (BigModel, whose pricing page is JavaScript-rendered and returned no content) and for Qwen VL models (Model Studio) was not retrieved.
- Gemini's mobile-environment coordinate system and screenshot sizing were not confirmed.
- I could not research Anthropic, OpenAI, or Google API credit programs for students in India (the search budget ran out).
- I found no benchmark on Hindi or Hinglish instruction following for GUI agents.

## 4. Task shortcuts (deep links, intents, official APIs, MCP servers) that make the demo tasks reliable

### Takeaway
Only rides, maps, and messaging have real shortcuts:
- **Uber:** a deep link opens the app with pickup and drop prefilled, so the agent only picks the ride type, selects Cash, and confirms.
- **Ola:** a universal link can jump to the confirmation page, but it requires an Ola-issued XAPP token.
- **Google Maps:** URLs give transit directions and place searches with no API key.
- **WhatsApp:** wa.me links prefill messages.

Groceries and doctor booking have no public API a custom Android app can use within 48 hours:
- Swiggy's MCP needs an allowlisted OAuth redirect, and AI-chat orders are COD-only.
- Zomato's MCP bans third-party apps.
- Blinkit and Zepto have nothing official.
- Practo and Apollo 24|7 have no public booking API.

Those flows need UI automation with spoken confirmation.

### Cited Findings

**Uber** ([Uber deep links](https://developer.uber.com/docs/riders/ride-requests/tutorials/deep-links/introduction))
- Standard link example: `uber://?action=setPickup&pickup=my_location&dropoff[latitude]=...&dropoff[longitude]=...`. It also takes `pickup[nickname]`, `pickup[formatted_address]`, and the matching `dropoff[...]` keys.
- Universal link: `https://m.uber.com/looking`, with a JSON `pickup` object and a `drop` list (multi-stop).
- `product_id` comes from the Products endpoint, requires a pickup location, and varies by location.
- `payment_method_id` is a UUID that pre-selects a payment method.
- `client_id` appears in every example. Destination details "will not appear until the user clicks on 'Set Pickup Location'" on Android, so the link prefills rather than books.

**Ola** ([Ola deep linking](https://developers.olacabs.com/docs/deep-linking))
- Web link: `http://book.olacabs.com/?lat=12.935&lng=77.614&category=compact&utm_source=12343&drop_lat=12.979&drop_lng=77.590&dsw=yes`.
- Universal link: `https://olawebcdn.com/assets/ola-universal-link.html?...` with `landing_page=bk`, and `bk_act=rn` to open the confirmation page.
- Categories include `auto`, `compact` (Mini), `economy_sedan`, `luxury_sedan` (Prime), `bike`, `share`, `outstation`, `local` (Rentals).
- `utm_source` is mandatory and must be an "XAPP token received from Ola". The page does not explain how to obtain one, and it does not mention payment.

**Google Maps** ([Maps URLs](https://developers.google.com/maps/documentation/urls/get-started))
- Directions: `https://www.google.com/maps/dir/?api=1&origin=...&destination=...&travelmode=transit` (modes: driving, walking, bicycling, two-wheeler, transit). `dir_action=navigate` starts navigation.
- Search: `https://www.google.com/maps/search/?api=1&query=...`.
- "You don't need a Google API key to use Maps URLs", and on Android they open the Google Maps app if it is installed.

**Swiggy MCP**
- Servers: `https://mcp.swiggy.com/food`, `https://mcp.swiggy.com/im` (Instamart), `/dineout`, `/scenes`. Streamable HTTP, OAuth 2.1 with PKCE, login by Swiggy phone number and OTP. ([Swiggy consumer docs](https://mcp.swiggy.com/builders/docs/start/consumer/use-in-ai-client.md))
- Works with Claude Desktop, ChatGPT, Cursor, VS Code, Windsurf, and "any MCP client with remote server support". ([Swiggy consumer docs](https://mcp.swiggy.com/builders/docs/start/consumer/use-in-ai-client.md))
- New clients that need a custom redirect scheme must email builders@swiggy.in to have it allowlisted. Sessions expire, and a 401 after a few days means redoing OAuth. ([Swiggy consumer docs](https://mcp.swiggy.com/builders/docs/start/consumer/use-in-ai-client.md))
- "Production access is invite-based today" through the Builders Club. Swiggy has an India-only user base. ([What is Swiggy MCP](https://mcp.swiggy.com/builders/docs/start/what-is-swiggy-mcp/))
- Instamart tool count conflicts: 16 per the docs, 13 per press. ([What is Swiggy MCP](https://mcp.swiggy.com/builders/docs/start/what-is-swiggy-mcp/); [Swiggy press release](https://www.swiggy.com/corporate/?p=16731), search summary)
- Several January 2026 reports say AI-chat orders support cash on delivery only. ([Analytics India Magazine](https://analyticsindiamag.com/ai-news/swiggy-now-lets-you-order-via-chatgpt); [Analytics Insight](https://www.analyticsinsight.net/news/swiggy-orders-now-possible-through-chatgpt-gemini-claude-40000-items-available)) (search summary)

**Zomato, Blinkit, Zepto**
- Zomato MCP: endpoint `https://mcp-server.zomato.com/mcp`. OAuth works only for whitelisted redirect URIs (Claude, ChatGPT, VS Code, Postman). Payment by QR code. Food only. ([Zomato MCP manifest](https://github.com/Zomato/mcp-server-manifest))
- Zomato's terms: "We are not allowing any third party apps to be built on top of Zomato MCP right now". ([Zomato MCP manifest](https://github.com/Zomato/mcp-server-manifest))
- Blinkit: no official MCP found, only an unofficial community server. Zepto: an internal Zepto Cafe tool that drives Zepto's website with Playwright, not available to consumers. ([Analytics India Magazine](https://analyticsindiamag.com/ai-news-updates/zepto-cafe-now-lets-you-order-via-ai-models)) (search summary)

**Namma Yatri and ONDC**
- Namma Yatri is open source: AGPL-3.0, Haskell, 2,585 stars, pushed 2026-11-27, last release v23.0.0 in Feb 2024. ([GitHub](https://github.com/nammayatri/nammayatri))
- It joined ONDC in March 2023 and is built on Beckn. ([MediaNama](https://www.medianama.com/2023/03/223-namma-yatri-ride-hailing-app-ondc/)) (search summary)
- No public deep-link or buyer-app integration docs turned up ([ONDC public transport](https://ondc.org/pages/public-transport.html), search summary).

**Doctor booking**
- No official public Practo booking API or Apollo 24|7 deep-link scheme was found. A consultancy blog claims Practo partner APIs are given to registered healthcare businesses (unverified) ([rapidevelopers](https://www.rapidevelopers.com/md/lovable-integration/practo), search summary).
- Apollo 24|7 built booking on WhatsApp Flows with Infobip. ([WhatsApp Business case study](https://business.whatsapp.com/resources/success-stories/apollo-24-7)) (search summary)

**Google Forms and WhatsApp**
- Google Forms: Apps Script's `FormResponse.submit()` and `toPrefilledUrl()` are the official routes, for forms you control ([Apps Script FormResponse](https://developers.google.com/apps-script/reference/forms/form-response)).
- Prefilled links use `entry.<id>=value`. POSTing to `/formResponse` is undocumented; one tool says it also sends the form's `fbzx` token and warns to submit only to forms you are permitted to automate ([Apify tool page](https://apify.com/subimpact/google-form-bulk-submit), search summary).
- WhatsApp click-to-chat: `https://wa.me/<number>?text=<urlencoded>`, with the number in full international format and no plus sign, leading zeros, brackets, or dashes. `https://wa.me/?text=...` opens a contact picker. ([WhatsApp FAQ](https://faq.whatsapp.com/5913398998672934/?locale=en_US))

**Stays**
- An Airbnb search MCP server exists: openbnb-org/mcp-server-airbnb, 568 stars, MIT, v0.3.0 on 2026-08-06. ([GitHub](https://github.com/openbnb-org/mcp-server-airbnb))

### Inferences

Shortcut plan per demo task (my synthesis):

| Task | Recommended route | Expected automated steps |
|---|---|---|
| Ride | Geocode the spoken destination, fire the Uber deep link with `pickup=my_location`, then let the agent pick the product, switch payment to Cash in the UI, read out fare and ETA, ask for confirmation, and tap Request. Use Ola only if an XAPP token can be obtained quickly; otherwise automate Ola or Rapido UI from the home screen. | About 3 to 6 instead of about 15 to 25 |
| Metro / transit | Maps URL with `travelmode=transit`. The agent reads the route summary from the Maps accessibility tree and speaks it. | Little or no screen automation |
| Groceries (COD) | UI automation of one app (whichever has the cleanest accessibility tree on test phones). Hard rules: select COD, read the cart and total aloud, require a second spoken "haan" before the final tap, and stop if COD is not offered. | Full UI automation |
| Doctor appointment | Practo UI automation up to slot selection, then confirmation. Fallback: open the clinic's phone number with a dial intent so the elder can call. | Full UI automation |
| Google Form from a WhatsApp group | Read the link from the chat or a notification. Open it in Chrome, which exposes an accessibility tree for web pages. Ask the questions by voice, fill the fields, read back, then confirm Submit. Prefilled `entry.` links are a speed-up when entry IDs are known. | Partial automation |
| Pilgrimage stay | Maps search URL (for example, "dharamshala near [temple]"). The agent reads the top results and calls or opens the listing on request. Airbnb MCP is a stretch goal and not India-specific. | Little or no screen automation |
| Messages to family | `wa.me/<child number>?text=...`, then the agent (or the elder) taps Send. | One tap |

- **Swiggy Instamart through MCP:** technically the cleanest grocery path, since it is COD-only, which matches the product's rule. But a custom Android client needs its OAuth redirect allowlisted by Swiggy, which is unlikely within 48 hours. Borrowing another client's allowlisted redirect would be improper. Email builders@swiggy.in anyway, and mention it in the pitch as the production path.
- **Real bookings dispatch real drivers and riders.** Build a "rehearsal mode" that stops one tap before an irreversible action, and make the final tap require the explicit spoken yes. That is also the consent design.
- **Package visibility:** confirm each target app's package name on a real device (Settings > Apps, or the Play Store URL `id=`) and declare `<queries>` entries (or `QUERY_ALL_PACKAGES` for the sideloaded build) so launch intents resolve on Android 11+. This is from memory and not re-verified in this pass.

### Gaps
- I found no public deep-link docs for Rapido or Namma Yatri, and no documented quick way to get an Ola XAPP token.
- I did not confirm whether Uber's deep link works without a valid `client_id` in India, or whether Cash can be preselected without API access to the user's payment-method UUID.
- Swiggy's own docs do not state the payment rule. COD-only rests on press reports.
- COD availability on Blinkit, Zepto, and Instamart (in-app, by area and user) was not verified.
- I found no official Practo or Apollo 24|7 booking or deep-link interfaces, and no AppFunctions adoption by Uber, Ola, Rapido, Blinkit, Zepto, or Swiggy.

## 5. Family and audit layer: tamper-evident log, live family view, notifications, reminders

### Takeaway
The quickest robust combination:
- **Supabase** (Postgres, Realtime, and Edge Functions on the free plan) holding an append-only, hash-chained action log;
- a one-page web dashboard subscribed through Realtime;
- a **Telegram bot** for alerts to the adult children (free, no approvals, but each child must message the bot first).

WhatsApp works only through the Cloud API test number (up to 5 pre-verified recipients) or the Twilio sandbox (3-day opt-in). SMS is effectively blocked by India's DLT registration. Reminders should use AlarmManager exact alarms (`setAlarmClock`, or `setExactAndAllowWhileIdle` with the user-granted `SCHEDULE_EXACT_ALARM`) plus TTS, escalate to family after a timeout, and include an onboarding step to exempt the app from OEM battery killers.

### Cited Findings

**Backend options**
- **Supabase Free plan:** 2 active projects, 500 MB database per project, 50,000 MAU, 200 Realtime concurrent peak connections, 2 million Realtime messages per month (256 KB max), 500,000 Edge Function invocations, 5 GB egress. "Free projects are paused after 1 week of inactivity." ([Supabase pricing](https://supabase.com/pricing))
- Supabase's generic table-auditing extension `supabase/supa_audit` is archived (670 stars, Apache-2.0, last push 2024-01-03), so don't depend on it. ([GitHub](https://github.com/supabase/supa_audit))
- **Firebase Spark plan:** Cloud Messaging is "No-cost". Firestore allows 1 GiB stored, 50K reads, 20K writes, and 20K deletes per day. Realtime Database allows 100 simultaneous connections and 1 GB storage. Cloud Functions are not available on Spark (Blaze only), and Phone Auth SMS has no Spark allowance. ([Firebase pricing](https://firebase.google.com/pricing))

**Notification channels**
- **Telegram:** "By default, bots are able to message their users at no cost". Limits are about 1 message per second per chat, 20 per minute in a group, and about 30 per second in bulk ([Telegram Bots FAQ](https://core.telegram.org/bots/faq)). "Bots can't start conversations with users. A user must either add them to a group or send them a message first", and bots are created through @BotFather ([Telegram Bots](https://core.telegram.org/bots)).
- **WhatsApp Cloud API:** the test number can "send free messages to up to 5 recipient phone numbers" that are added and verified. Messages to numbers outside the list fail with error 131030. A pre-approved `hello_world` template is provided. Templates do not need an open 24-hour window, but free-form messages do. ([Meta Cloud API get started](https://developers.facebook.com/documentation/business-messaging/whatsapp/get-started)) (search summary)
- **Twilio WhatsApp Sandbox:** each recipient sends "join <code>". "The Sandbox session expires three days after joining." It sends at most "one message every three seconds". Custom templates are not supported. Trial accounts include 100 WhatsApp messages. It is for "testing and discovery purposes only". ([Twilio docs](https://www.twilio.com/docs/whatsapp/sandbox))
- **SMS in India:** DLT registration is mandatory (entity PE ID, sender header, and per-template IDs in every message). Messages fail without approved registration, and template approval is reported to take days. ([Plivo DLT guide](https://www.plivo.com/docs/sms/concepts/dlt-registration-process); [AWS India sender ID](https://docs.aws.amazon.com/sms-voice/latest/userguide/registrations-sms-senderid-india.html)) (search summary)

**Reminders** ([Android alarms guide](https://developer.android.com/develop/background-work/services/alarms/schedule))
- Exact alarms require "Alarms & reminders" special access. `SCHEDULE_EXACT_ALARM` is user-granted and "not pre-granted to fresh installs of apps targeting Android 13 (API level 33) and higher". Check it with `canScheduleExactAlarms()` and send the user to `ACTION_REQUEST_SCHEDULE_EXACT_ALARM`.
- `USE_EXACT_ALARM` is auto-granted but limited to specific use cases and subject to Play policy.
- `setAlarmClock()` alarms are ones the "system never adjusts", and the system "leaves low-power modes if necessary to deliver" them. `setExactAndAllowWhileIdle()` works under battery saving.
- Inexact alarms on Android 12+ may fire up to an hour late. `setWindow` windows under 10 minutes get clipped. WorkManager periodic work has a 15-minute minimum.
- "All alarms are canceled when a device shuts down", so re-register them from a `BOOT_COMPLETED` receiver.

**OEM battery killers**
- dontkillmyapp ranks Huawei, Xiaomi, OnePlus, and Samsung as the worst background-app killers (score 5), then Meizu, Asus, and Oppo (4), and Vivo, realme, Motorola, and Tecno (3). AOSP/Pixel, Nokia, and HTC are best. ([dontkillmyapp](https://dontkillmyapp.com/))

### Inferences

**Tamper-evident log design** (standard hash chaining; my design, not from a cited source):
- Table `actions(id bigserial, device_id, ts, actor ('agent'|'user'|'system'), app, step, intent_text, action_json, consent ('asked'|'granted'|'denied'|'n/a'), result, screenshot_ref, prev_hash, hash)`.
- A `BEFORE INSERT` trigger computes `hash = sha256(prev_hash || canonical_json(row))`.
- Row Level Security allows INSERT and SELECT only, with no UPDATE or DELETE policies, so edits fail.
- The dashboard verifies the chain client-side and shows a "chain intact" badge.
- An Edge Function sends the latest head hash to the family Telegram chat in a daily digest, giving an external witness.
- Write entries from the phone through an Edge Function, not with the service key embedded in the APK.

**Live family view:** a single static page (Vercel, Netlify, or Supabase hosting) using supabase-js Realtime subscriptions on `actions` and `reminders`. Show a timeline of today's actions in plain language, consent decisions, and reminder status (taken, missed, escalated). That is a few hours of work.

**Notifications:**
- Telegram is the fastest free path. Onboarding: the child scans a QR code that opens `t.me/<bot>` and taps Start, and the bot records the `chat_id`. A `/start` payload could carry a pairing code, but that feature was not verified here.
- Use WhatsApp (Cloud API test number with up to 5 pre-registered child numbers) only for a demo "wow" moment.
- FCM only makes sense if the team also ships a family Android app. Skip it in 48 hours.

**Reminder and escalation loop:**
1. AlarmManager fires at time T (`setAlarmClock` for medicines).
2. A foreground notification shows a big "Le liya / Done" action, and TTS speaks the reminder in the elder's language.
3. If there is no acknowledgement in N minutes (say 10), it repeats once.
4. After that, it calls an Edge Function that alerts family on Telegram and writes a `reminder_missed` audit row.
5. Re-register alarms on boot, and walk the user through the battery "Unrestricted" setting and autostart on Xiaomi, Oppo, Vivo, realme, and Samsung during onboarding.
6. Keep the Supabase project active before judging, since free projects pause after 7 idle days.

### Gaps
- I did not verify Telegram `/start` deep-link payloads for account pairing.
- I did not research Android 14+ full-screen-intent permission rules for sideloaded reminder apps (relevant if reminders should take over the lock screen).
- I did not look up WhatsApp Cloud API production pricing and template approval times for India.
- I did not test how Supabase Realtime behaves with RLS-protected tables on the free tier.
- I found no cited reference implementation of a Postgres hash-chain audit log; the design above is my inference.

## 6. Are there existing open-source projects that already combine voice, an on-device Android agent, and family reporting?

### Takeaway
I found none that combine all three. The closest are:
- **Operit AI:** voice, on-device agent through Accessibility/Shizuku/Root, and MCP, but no family reporting; LGPL-3.0, active.
- **Blurr/Panda:** voice and an on-device agent, but no family reporting; personal-use license, stale since January 2026.

The family dashboard, audit chain, and escalation must be built from scratch.

### Cited Findings
- Operit offers continuous voice conversation, background wake-up, local or cloud STT/TTS, Accessibility/Shizuku/Root automation, MCP services, and APK releases. No caregiver or family-reporting feature is described. ([GitHub](https://github.com/AAswordman/Operit))
- Blurr/Panda is an "on-device AI agent for Android" using the Accessibility Service, with Gemini reasoning and Chirp TTS. It has a personal-use license and is a WIP. No caregiver feature is described. ([GitHub](https://github.com/Ayush0Chaudhary/blurr))
- Mobilerun Portal can stream notification events and connect out over a reverse WebSocket, which are useful building blocks for remote monitoring. It has no voice or agent of its own. ([GitHub](https://github.com/droidrun/mobilerun-portal))
- Gemini's Android app automation is closed-source, limited to flagship devices, and has no caregiver features described. ([Google blog](https://blog.google/innovation-and-ai/products/gemini-app/android-multi-step-tasks/))

### Inferences
- **The family layer is greenfield.** That is good for the pitch: an "agent with a transparent, tamper-evident trail for the family" is a clear differentiator from Gemini app automation and from all the open-source agents above.
- **Reference code:** read Operit for permission onboarding and voice UX ideas, and Blurr for a compact Kotlin accessibility-agent loop. Do not copy Blurr code under its license.

### Gaps
- The shared search budget ran out before a dedicated search for elder-care, caregiver, or family-safety Android agent repos. There may be small hackathon projects I did not find.

## 7. Recommended 48-hour stack and fallback plan

### Takeaway
Build one custom Kotlin app containing four pieces:
- an AccessibilityService agent (tree-first, screenshot fallback);
- a `TYPE_ACCESSIBILITY_OVERLAY` mic button;
- per-task deep-link shortcuts;
- a consent and COD rule engine.

It calls Gemini 3.8 Flash (free tier) through a small proxy, with Claude Sonnet 5.5 as a switchable fallback. It logs every step to a hash-chained Supabase table that a one-page dashboard and a Telegram bot surface to the family. Plan a fallback ladder that degrades gracefully, ending at a laptop + ADB stage demo and a recorded video:
- scripted flows;
- then guided "tap here" mode;
- then a laptop + ADB stage demo (Mobilerun or mobile-use with scrcpy);
- then a recorded video.

### Cited Findings (key facts the recommendation rests on)
- On-device control (tree, actions, gestures, global actions) is supported by the platform, and `takeScreenshot` exists from API 30. ([Android guide](https://developer.android.com/guide/topics/ui/accessibility/service); [TakeScreenshotCallback](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService.TakeScreenshotCallback))
- Accessibility overlays are trusted windows for touches, and `TYPE_APPLICATION_OVERLAY` is not. ([Android 12 behavior changes](https://developer.android.com/about/versions/12/behavior-changes-all))
- Play prohibits autonomous accessibility agents, so the app must be sideloaded. ([Play Console Help](https://support.google.com/googleplay/android-developer/answer/10964491?hl=en))
- Developer-verification enforcement goes global from January 2027. ([Android Developers Blog](https://developer.android.com/blog/posts/android-developer-verification-2027))
- Gemini 3.8 Flash has a free tier, supports computer use with a mobile environment, and costs $0.75 / $3.75 until Dec 31, 2026. ([AI Studio pricing](https://aistudio.google.com/docs/pricing); [AI Studio computer use](https://aistudio.google.com/docs/computer-use))
- Claude Sonnet 5.5 and Haiku 5.5 support `computer_toolset_20260801`. ([Claude computer use docs](https://platform.claude.com/docs/en/agents-and-tools/tool-use/computer-use-tool))
- The decision role needs a frontier-class model, and multi-agent frontier systems take minutes per task. ([arXiv](https://arxiv.org/html/2602.07787))
- The Uber deep link prefills pickup and drop, Maps URLs need no key, and wa.me prefills messages. ([Uber](https://developer.uber.com/docs/riders/ride-requests/tutorials/deep-links/introduction); [Maps URLs](https://developers.google.com/maps/documentation/urls/get-started); [WhatsApp FAQ](https://faq.whatsapp.com/5913398998672934/?locale=en_US))
- Supabase free limits, Telegram free messaging, and the WhatsApp test-number limit of 5 recipients. ([Supabase](https://supabase.com/pricing); [Telegram FAQ](https://core.telegram.org/bots/faq); [Meta](https://developers.facebook.com/documentation/business-messaging/whatsapp/get-started))
- Exact-alarm permission rules. ([Android alarms](https://developer.android.com/develop/background-work/services/alarms/schedule))
- Mobilerun and mobile-use are maintained laptop + ADB agents usable as a stage fallback. ([Mobilerun](https://github.com/droidrun/mobilerun); [mobile-use](https://github.com/minitap-ai/mobile-use))

### Inferences

**Recommended stack (my synthesis):**

| Layer | Choice | Why |
|---|---|---|
| App shell | Kotlin + Jetpack Compose, `minSdk 30`, sideloaded APK (GitHub Release link + QR) | `takeScreenshot` available; no Play review |
| Screen control | Own `AccessibilityService`: tree serializer (visible nodes with text, content description, view id, clickable/editable flags, bounds, short node ids), node actions first, `dispatchGesture` taps by bounds second, `takeScreenshot` only when the tree is thin | Fast, cheap, works with text-only models |
| Visible feedback | `TYPE_ACCESSIBILITY_OVERLAY` mic pill + step banner ("Uber khol raha hoon...") + highlight box on the node about to be tapped | Judges "watch it happen"; trusted overlay |
| Agent loop | On-device loop, max about 20 steps, with tools: `tap`, `type`, `scroll`, `back`, `home`, `open_app`, `open_url`, `wait`, `ask_user`, `confirm_consequential`, `done` | Consent is a first-class tool, so the model must call it before booking or ordering |
| LLM | Primary Gemini 3.8 Flash (free tier, through Firebase AI Logic or the proxy); fallback Claude Sonnet 5.5; Haiku 5.5 or Flash-Lite for intent parsing, Hindi replies, and audit summaries | Cost and free tier; Claude for hard recoveries |
| Shortcuts | Skills table: ride (Uber deep link, then Cash, then confirm), transit (Maps URL), message (wa.me), form (open link, fill), stay (Maps search), groceries (UI flow, COD guard) | Fewer steps means fewer failures |
| Rules engine (deterministic, outside the LLM) | COD-only check; double spoken confirmation before Request, Place order, or Book; spend cap; never touch UPI, banking, or OTP screens; stop word ("ruko") | Safety does not rely on the model |
| Backend | Supabase: `actions` (hash-chained, insert-only RLS), `reminders`, `devices`; Edge Functions for the LLM proxy, Telegram send, and escalation | One free service covers everything |
| Family view | Static web page with Supabase Realtime + Telegram bot alerts and daily digest with chain head hash | No family app needed |
| Reminders | AlarmManager `setAlarmClock`, TTS, notification action, escalation after 10 minutes, boot re-register, battery-exemption onboarding | Reliable on Indian OEM phones |

**48-hour split for two people:**
- **Hours 0 to 6:**
  - Person A: accessibility service, tree dump, tap/type/back working on Uber.
  - Person B: Supabase schema, insert-only RLS, hash trigger, Telegram bot.
- **Hours 6 to 18:**
  - Person A: LLM loop with tools, Uber deep link, Cash, and the consent flow end to end.
  - Person B: dashboard, reminders with TTS and escalation, onboarding wizard (restricted settings, accessibility, alarms, battery).
- **Hours 18 to 32:**
  - Person A: grocery COD flow on one app, Maps transit, wa.me.
  - Person B: audit logging from every step, consent rows, daily digest, model-switch flag in the proxy.
- **Hours 32 to 44:** hardening on 2 to 3 different phones (Xiaomi or Samsung plus one more), retries, step timeouts, a "ruko" stop control, rehearsal mode.
- **Hours 44 to 48:** clean-install rehearsal exactly as a judge would do it, a backup video, and printed QR codes for the APK and the dashboard.

**Fallback ladder (use the highest level that works on the day):**
1. **L0, full agent:** spoken request, deep-link shortcut, LLM steps, consent, done, audit, family alert.
2. **L1, scripted flows:** for the 2 to 3 rehearsed apps, deterministic node-selector scripts (text or view-id matching). The LLM only parses intent and speaks. This is Play-policy-friendly ("rule-based automation") and immune to model latency or quota.
3. **L2, guided mode:** if automation is blocked (restricted settings not granted, sensitive views, Advanced Protection), open the deep link and use the overlay to point at what to tap while speaking instructions. The audit log still records everything.
4. **L3, stage fallback:** a laptop running Mobilerun or Minitap mobile-use over ADB, with scrcpy mirroring to the projector, clearly labeled as the "developer mode" path.
5. **L4:** a pre-recorded video of the full flow, including the family dashboard updating live.
6. **Model fallback:** a proxy flag switches Gemini and Claude without rebuilding the APK. Link Gemini billing (Tier 1 upgrades are typically instant) in case free-tier limits bite during judging.
7. **Notification fallback:** Telegram first, then WhatsApp test number (pre-registered numbers), then the dashboard alone.

**Demo-day checklist (inferred risks):**
- the judge's phone may lack Uber or Ola or not be logged in, so detect this and fall back to Maps plus guided mode;
- rehearsal mode on by default, so no real driver is dispatched without an explicit "haan, book karo";
- confirm Supabase is not paused;
- confirm current Gemini model IDs (Dec 1, 2026 reroutes);
- carry a pre-configured backup phone.

### Gaps (test these in the first hours)
- Whether the restricted-settings flow appears for the team's chosen distribution method on Android 13 to 16 devices from Xiaomi, Samsung, and Oppo/Vivo.
- Whether Uber, Ola, and the chosen grocery app expose usable accessibility trees, and whether their checkout or payment views are blocked by FLAG_SECURE or sensitive-view protection.
- Real per-step latency and free-tier rate limits for Gemini 3.8 Flash, and the latency of Claude Sonnet 5.5 as fallback.
- Whether the Uber deep link with `pickup=my_location` behaves as documented in India, and whether Cash is selectable for the judge's account.
