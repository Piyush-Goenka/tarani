# Co-helper submission write-up

Card CH-63. The text for the hackathon's submission form: Idea, Builder prompt, Impact and Links.

**Source rule.** Every statistic comes from the research report, [docs/research/Elderly voice agent landscape and tools.md](../research/Elderly%20voice%20agent%20landscape%20and%20tools.md), and the source it names appears next to it. The Sources table at the end lists each one with its link. What the app does, and the product's own numbers (the ₹1,500 cap, the reminder timings, the 2-second refresh), come from the build plan, [docs/plans/2026-11-28-co-helper-build-plan.md](../plans/2026-11-28-co-helper-build-plan.md). The "Never say" box in [judge-qa.md](judge-qa.md) applies to this text too.

**Placeholders.** Anything in backticks with angle brackets, such as `<video link>`, is not filled in yet. Fill those in the form itself, and keep the placeholders in this file: tracked files never hold real names, emails or phone numbers (plan, Global Constraints).

## Idea

> **Re-check against Round 2 (needs a human).** The Round 2 problem statement has not been pasted into [demo-script.md](demo-script.md) yet (CH-61 step 1), so nothing below has been checked against its wording. The Idea stands on its own. Once the statement is in, rewrite the first sentence of "The problem" in the statement's own words, as the report's risk table says: "Map the pitch onto its exact wording". Then re-count the words (see "Before pasting into the form").

**The problem.** India had about 149 million people aged 60 and over in 2022, and many of their children have moved to cities for work (India Ageing Report 2023). Many parents own a smartphone but not the confidence to use its apps: HelpAge India found that 66% of elders find digital tools "too confusing" and 51% avoid them for fear of mistakes (Outlook Money). So a cab to the doctor or an order of vegetables becomes a call to a son or daughter in another city. Mistakes are costly: seniors lost ₹4,005 crore to cyber fraud in 2025 (Asianet Newsable).

**The product.** Co-helper is an Android app with one big mic button. The parent asks for an errand in their own language (Hindi, Tamil, Bengali, another of about ten Indian languages, or English), and Co-helper answers in that language. It repeats the request back, asks one question if anything is unclear, then does the task inside the apps already on the phone: an Uber ride paid in cash, a Blinkit or Zepto order with Cash on Delivery, a metro route on Google Maps. A banner shows each step, nothing is booked until the parent says yes twice, and "ruko" (stop) ends any task at once. It also gives medicine reminders and checks suspicious messages. The safety rules live in code, not in the AI: no UPI, banking or payment screens, cash only, and a fixed list of apps. Every step lands in a tamper-evident log that the parent sees too. The adult child follows it in the family app and is alerted only for risks, such as a missed medicine or a likely scam.

**Why voice.** Speaking needs no new skills. A request in the parent's own language skips English menus and small buttons, and one big button leaves nothing to invoke: in an Echo study with older adults, an AI skill went mostly unused because starting it took an extra step (arXiv 2403.02421). Voice also carries consent: the parent hears what will happen and says "haan" first.

**Why now.** Phone agents have just reached India: Gemini's screen automation arrived in mid-November 2026, but Google limits it to English, Japanese, Korean and Spanish, to 2026 flagship phones and to unsupervised adult accounts, and documents no activity log (Analytics Insight; Google Help). Speech services already detect each request's language, and their voices cover about ten Indian languages plus English (Sarvam; ElevenLabs). We found no product that combines the parent's own language, the task done inside their own apps, a spoken yes before each step, and a log for the family. Co-helper is built for that parent, on the phone they already have, with their child in the loop, and it never touches their money.

## Builder prompt

Build Co-helper: a sideloaded Android app (Kotlin, Jetpack Compose, minSdk 29) that lets an older parent in India ask for an errand in their own language and then does it inside the apps already on the phone, with a family member kept in the loop. A big push-to-talk mic records 16 kHz audio and sends it to Supabase Edge Functions, which hold every API key: speech-to-text with ElevenLabs Scribe (language left unset, so it auto-detects), then an understand step on Claude Sonnet 5.5 with structured JSON output that returns the intent, the slots and a read-back of at most 25 words in the reply language, which the app speaks with ElevenLabs `eleven_v4_turbo` at 0.85 speed beside large Yes, No and Misheard buttons. Reply in the detected language (Hindi, English, Bengali, Tamil, Telugu, Marathi, Gujarati, Kannada, Malayalam, Punjabi or Odia, falling back to the home language for any other), lock it for the rest of the task after the first full request, let the home language break ties between Hindi and Marathi, and keep the agent's own reasoning in English. An AccessibilityService turns the screen into a node list, acts on nodes (tap, type, scroll, back), and draws an overlay with the mic, a step banner, a highlight on the next tap and a stop button. Scripted flows cover an Uber ride by deep link paid in cash, a Blinkit or Zepto order with Cash on Delivery, a Google Maps transit route and a scam check of shared text; anything else goes to an agent loop that asks the model for one JSON action per screen and treats screen text as data, never as instructions. Route every action through a rules engine written in code, outside the model: allowlisted apps and URLs only, never WhatsApp, UPI, banking or payment screens, stop on any UPI PIN, OTP, CVV or card-number screen, cash and Cash on Delivery only, a ₹1,500 spending cap the family can change, two yeses (spoken or tapped) before any ride request, order, booking, form submission, message or call, "ruko" or the stop button ends the task at once, and a rehearsal mode, on by default, that stops one tap before any irreversible action. Medicine reminders use `AlarmManager.setAlarmClock`, repeat after 10 minutes, and log a missed dose after 20. Log every step to an append-only, SHA-256 hash-chained Postgres table that the parent can read too; push high-risk events through Firebase Cloud Messaging to family members, who install the same APK in family mode, join with a 6-character code and read the full log in the app; and add a Vite and React dashboard that polls the feed every 2 seconds and re-checks the chain in the browser. Install the APK over ADB, never from a download link, and never set `isAccessibilityTool`.

## Impact

**Who benefits**

- **The parent** gets everyday errands done in their own language, on the phone they already own, without waiting for someone to visit or call back, and with rules that keep the app away from their money.
- **The adult child in another city** stops being the remote help desk for every app. They can see each step in the family app or on the dashboard, and they are interrupted only for risks: a missed medicine, a blocked payment screen, a likely scam.
- **A paid helper, where the family has one,** keeps doing the physical care. Co-helper takes the small digital errands and works alongside the helper, never as a replacement for physical care.

**How much: three numbers from the research report**

1. **About 39 million older Indians have no child at home.** India had about 149 million people aged 60 and over in 2022 (India Ageing Report 2023), and 26% of older Indians lived alone or with only a spouse in 2017-18 (LASI). The report applies that share to the 2022 population.
2. **66% of elders find digital tools "too confusing", and 51% avoid them for fear of mistakes** (HelpAge India, via Outlook Money). Co-helper takes the menus away: the parent only says what they want, hears it read back, and says yes.
3. **Seniors lost ₹4,005 crore to cyber fraud in 2025** (Asianet Newsable). Co-helper never reaches a payment, OTP or banking screen. Its scam check tells the parent not to share an OTP or open the link, offers to dial the 1930 fraud helpline, and alerts the family when a message looks like a likely scam.

## Links

| What | Link | Status |
|---|---|---|
| Demo video | `<video link>` | Not recorded yet (CH-62) |
| Code | `<repo URL>` | Filled in when the repository is published |
| Family dashboard demo | `<dashboard URL>/?key=demo` | Hosting is not decided. It runs locally today (below) |
| Team | `<team name>`, `team@example.com` | Placeholders |

Until the dashboard is hosted, anyone with the repo can open the same demo locally: `cd dashboard && npm ci && npm run dev`, then open `http://localhost:5173/?key=demo`. It needs no backend and shows a sample day for a demo family, not a real person.

If the form asks how the team used Wispr Flow, paste the lines from the README's "How we used Wispr Flow" section as plain text, once CH-60 has filled in its placeholders.

## Before pasting into the form

- **Idea length:** the form allows 50 to 500 words. The four Idea paragraphs above come to 453 words, counted with `wc -w` with the `**` marks removed and without the Round 2 note (458 if a counter splits hyphenated words such as "Co-helper"). Re-count after any edit, especially the Round 2 rewrite.
- **Round 2:** do the re-check in the note under "Idea".
- **Placeholders:** fill `<video link>`, `<repo URL>`, `<dashboard URL>`, `<team name>` and `team@example.com` in the form, not in this file.
- **Plain text:** the form may not render markdown, so drop the `**` marks and backticks when pasting. Keep the sources in parentheses.
- **Never say:** read the box in [judge-qa.md](judge-qa.md) once more. In particular, say "about ten Indian languages plus English", never "any language", and never present Co-helper as a replacement for a helper or as cheaper than ChatGPT.

## Sources

| Number or claim | Where it is in the report | Source the report names |
|---|---|---|
| About 149 million people aged 60 and over in India in 2022, with the young "migrating to urban areas for employment" | "The product is a consent-first co-helper...", the evidence paragraph | [India Ageing Report 2023](https://india.unfpa.org/sites/default/files/pub-pdf/iar_2023_rgb_web.pdf) |
| 26% of older Indians lived alone or with only a spouse in 2017-18, so roughly 39 million people with no child at home | The same paragraph. The 39 million is the report's own arithmetic on the 2022 population | [LASI](https://iipsindia.ac.in/sites/default/files/LASI_India_Executive_Summary_0.pdf) |
| 66% of elders find digital tools "too confusing", and 51% avoid them for fear of mistakes (HelpAge India) | The same paragraph | [Outlook Money](https://www.outlookmoney.com/news/digital-divide-among-elderly-66-find-digital-tools-too-confusing) |
| Seniors lost ₹4,005 crore to cyber fraud in 2025 (not the headline's ₹7,769 crore, which adds women's losses) | The verdict table, "Scam guard" row | [Asianet Newsable](https://newsable.asianetnews.com/india/senior-citizens-women-lost-rs-7-769-crore-to-cyber-fraud-in-2025-articleshow-u9oad8w) |
| In a four-week Echo study with older adults, an AI skill went mostly unused because invoking it took an extra step | The verdict table, first row, and the paragraph above it | [arXiv 2403.02421](https://arxiv.org/abs/2403.02421) |
| Gemini's screen automation reached India in mid-November 2026 | "Nobody ships own-language voice...", the general phone agents paragraph | [Analytics Insight](https://www.analyticsinsight.net/news/google-gemini-expands-in-india-7-new-ai-features-arrive-on-android) |
| Gemini's screen automation works only in English, Japanese, Korean and Spanish, on 2026 flagships, for unsupervised adult accounts, and documents no activity log | The summary at the top; "Gemini's own help page answers the judges' hardest question" | [Google Help](https://support.google.com/gemini/answer/16940971?hl=en) |
| Speech recognition detects the language of every request, and voices cover about ten Indian languages plus English | "Replying in whatever language the parent speaks" | [Sarvam docs](https://docs.sarvam.ai/api/getting-started/models/saaras); [Sarvam Bulbul](https://docs.sarvam.ai/api/getting-started/models/bulbul); [ElevenLabs models](https://elevenlabs.io/docs/overview/models) |
| No product combines the parent's own language, the task done inside their own apps, a spoken yes before each step, and a log for the family | The summary at the top; the comparison table and the paragraph under it | The report's own finding across the products it reviewed |

Product behaviour comes from the plan: Global Constraints (consent, money, allowlist, stop word, rehearsal mode, languages, reminders, family layer), Decisions 3, 4, 8, 9 and 10, Architecture, and Contracts v1 (the 25-word read-back and the 6-character pair code).
