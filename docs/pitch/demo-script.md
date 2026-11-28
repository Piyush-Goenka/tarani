# Co-helper demo script

Card CH-61. This file holds the 2-minute video script, the live finale script, and what to do at each step when something breaks. Answers to judges' questions are in [judge-qa.md](judge-qa.md).

**Source rule.** Every number and outside claim comes from the research report, [docs/research/Elderly voice agent landscape and tools.md](../research/Elderly%20voice%20agent%20landscape%20and%20tools.md), with its source named next to it. What the app does comes from the build plan, [docs/plans/2026-11-28-co-helper-build-plan.md](../plans/2026-11-28-co-helper-build-plan.md), and the board cards named in brackets. If a line is not in this file or in `judge-qa.md`, do not say it on stage. Read the "Never say" box in `judge-qa.md` before every rehearsal.

People are named only by role: **Presenter**, **Parent phone holder** and **Family phone holder**.

## 1. Round 2 problem statement

> **PENDING (needs a human):** paste the exact Round 2 problem statement from the hackathon dashboard below, word for word. Nothing in this file has been checked against it yet.
>
> `[PASTE THE EXACT ROUND 2 PROBLEM STATEMENT HERE]`

**Mapping (provisional):** Co-helper makes voice the primary interface for everyday access and healthcare routines: an older parent speaks in their own language (about ten Indian languages plus English), and it gets rides, groceries and medicine reminders done in the apps already on their phone, with two spoken yeses before every booking and their family kept in the loop.

Once the statement is pasted, rewrite that sentence in the statement's own words: the report's risk table says to "map the pitch onto its exact wording". Until then the sentence is mapped onto the Round 1 tracks (Civic services, Healthcare, Education, Small business, Everyday access) and the rule that voice is the primary interface, both recorded in `docs/research/notes/voice_stack.md`, section 7.

## 2. The 2-minute video

**Estimated running time: 1:53.** That is 203 spoken words at 130 words per minute (93.7 s), plus 19.5 s of pauses and silent shots. Reading it aloud against a timer is still pending: see the box under the timing table.

### How the estimate works

- Pace: 130 words per minute, a slow, clear speaking pace. The app's voice runs at 0.85 speed (plan, Global Constraints), which is close to it.
- Every spoken word counts: the Presenter's narration, the parent's lines and the app's replies, because they never overlap. The "Says" column is written exactly as spoken and is what was counted, so numbers appear in words ("four thousand and five crore rupees" counts as 6 words).
- Allowances: 0.5 s for each change of speaker (after trimming dead air), plus the silent shots named in the timing table.
- The narration runs over the silent automation, so that footage has to be cut to fit under it: about 7 s in beat 2 and 6 s in beat 4.

### Who and what is on screen

- **Parent phone holder** speaks the parent's lines into phone 1, the parent phone. Phone 1's screen is recorded with its own recorder or scrcpy (CH-62).
- **Family phone holder** holds phone 3, in family mode, for the notification shot in beat 5.
- **Presenter** records the narration and captures the dashboard on the laptop.
- **Wispr Flow appears only on the Mac, never on a phone.** Flow's Android bubble needs Android 13 or later (report, "Wispr Flow belongs in the build process..."; TechCrunch, Wispr), and the team's demo phone, a POCO F1, runs Android 10 (MIUI 12). Co-helper itself runs on the POCO F1 (minSdk 29), and so do the Uber and grocery flows, but no beat shows the Flow bubble on it. The Flow moment is the end card in beat 6, played over a short clip of the team dictating into its coding tool with Flow on the Mac (from CH-60's screen recording).
- The app's lines show the expected wording. The read-backs come from the model (the contract fixtures named below), fares and totals are read off the target app's screen, and fixed phrases come from CH-53's phrase table. Re-time a beat if the real lines run longer.

### Beat 1. The problem (0:00 to 0:16)

Shot: phone 1 in the Parent phone holder's hands with a Google Form open (staged, dummy content), then two text cards.

| Who | Says (as spoken; counted) | Native script | On screen |
|---|---|---|---|
| Presenter (VO) | One of our parents struggled with a Google Form. In twenty twenty-two, one hundred forty-nine million Indians were sixty-plus. In twenty twenty-five, seniors lost four thousand and five crore rupees to cyber fraud. | | Card 1: "149 million people aged 60+ in India (2022). Source: India Ageing Report 2023." Card 2: "₹4,005 crore lost by seniors to cyber fraud in 2025. Source: Asianet Newsable." |

The story is the team's own, as the report records it: a teammate's parent struggled with a Google Form shared in a family WhatsApp group. Quote ₹4,005 crore only. The Asianet Newsable link's headline figure, ₹7,769 crore, adds women's losses to the seniors' figure (`docs/research/notes/india_needs.md`).

### Beat 2. Flow 1: an Uber ride in Hindi (0:16 to 0:44)

Shot: phone 1's screen. The home screen and big mic, then Uber with the step banner on top, the yellow highlight on each tap, and the large Yes, No and Misheard buttons (CH-12).

| Who | Says (as spoken; counted) | Native script | On screen (English caption) |
|---|---|---|---|
| Parent | Hanuman Mandir ke liye auto bula do. | हनुमान मंदिर के लिए ऑटो बुला दो। | "Call an auto to Hanuman Mandir." |
| App (read-back) | Hanuman Mandir ke liye auto bulaoon? | हनुमान मंदिर के लिए ऑटो बुलाऊँ? | "Shall I call an auto to Hanuman Mandir?" |
| Parent | Haan. | हाँ। | "Yes." |
| Presenter (VO) | Uber opens with the drop filled in. It picks the auto and switches to Cash. | | Uber opens through its deep link. The banner shows each step (for example "Uber खुल रहा है", "Uber is opening"). Caption: "The banner shows each step." |
| App (fare, first yes) | Auto, ek sau bees rupaye, teen minute mein. Book karoon? | ऑटो, ₹120, 3 मिनट में। बुक करूँ? | "Auto, ₹120, 3 minutes away. Shall I book?" |
| Parent | Haan. | हाँ। | "Yes." |
| App (second yes) | Pakka? Haan boliye to aage badhein. | पक्का? हाँ बोलिए तो आगे बढ़ें। | "Are you sure? Say yes and I will go ahead." |
| Parent | Haan. | हाँ। | "Yes." |
| App | Abhyaas poora hua. | अभ्यास पूरा हुआ। | "Practice run complete." Caption: "Rehearsal mode: stopped one tap before Request. Cash only." |

The two "haan" answers the card asks for are the two consent yeses before Request (CH-16). The first "haan" answers the read-back (CH-15). The read-back matches the fixture `contracts/fixtures/understand.response.ride-hi.json`. The place label must match the saved place on phone 1: CH-50 uses "Hanuman Mandir" or a real temple near the demo spot. The fare and arrival time are examples; the real ones are read off Uber's screen.

### Beat 3. The same request in Tamil (0:44 to 0:57)

Shot: phone 1, the home screen and mic.

| Who | Says (as spoken; counted) | Native script | On screen (English caption) |
|---|---|---|---|
| Presenter (VO) | Now the same request in Tamil. | | |
| Parent | Hanuman mandirukku auto vendum. | ஹனுமான் மந்திருக்கு ஆட்டோ வேண்டும். | "I need an auto to Hanuman Mandir." |
| App (read-back) | Hanuman mandirukku auto book seyyattuma? Aam allathu illai endru sollungal. | ஹனுமான் மந்திருக்கு ஆட்டோ புக் செய்யட்டுமா? ஆம் அல்லது இல்லை என்று சொல்லுங்கள். | "Shall I book an auto to Hanuman Mandir? Say yes or no." Optional caption: "Gemini's screen automation works only in English, Japanese, Korean and Spanish. Source: Google Help." |

Cut after the read-back. Off camera, tap No to end the task. The Tamil request adapts CH-53's line (கோவிலுக்கு ஆட்டோ வேண்டும்) to name the saved place, and the reply is the fixture `contracts/fixtures/tts.request.tamil.json`. Both need the native review that CH-53 asks for.

Bengali alternative: "Hanuman mondire jawar jonno auto dako." (হনুমান মন্দিরে যাওয়ার জন্য অটো ডাকো।, adapted from CH-53). Re-time the beat if it is used. Use whichever language passes CH-53's run on the real phone: the report notes that ElevenLabs Scribe, the default speech recogniser, is clearly weaker in Tamil (word error rate 20.4, against 7.7 in Hindi; Voice of India benchmark, arXiv 2604.19151).

### Beat 4. Flow 2: a Cash on Delivery grocery order (0:57 to 1:20)

Shot: phone 1. Blinkit (or Zepto, whichever CH-51 runs) with the banner, then the cart with Cash on Delivery selected.

| Who | Says (as spoken; counted) | Native script | On screen (English caption) |
|---|---|---|---|
| Parent | Ek kilo shimla mirch mangwa do. | एक किलो शिमला मिर्च मँगवा दो। | "Order one kilo of capsicum." Then the label "(read-back and yes cut for time)". |
| Presenter (VO) | It searches Blinkit, adds the capsicum and makes sure it's Cash on Delivery. | | Search, ADD, the cart, and the payment row showing Cash on Delivery. |
| App (cart, first yes) | Shimla mirch ek kilo, kul paintaalis rupaye, cash on delivery. Order karoon? | शिमला मिर्च एक किलो, कुल ₹45, कैश ऑन डिलीवरी। ऑर्डर करूँ? | "Capsicum, 1 kg, total ₹45, Cash on Delivery. Shall I order?" |
| Parent | Haan. | हाँ। | "Yes." |
| App (second yes) | Pakka? Haan boliye to aage badhein. | पक्का? हाँ बोलिए तो आगे बढ़ें। | "Are you sure? Say yes and I will go ahead." |
| Parent | Haan. | हाँ। | "Yes." |
| App | Abhyaas poora hua. | अभ्यास पूरा हुआ। | "Practice run complete." Caption: "Rehearsal mode: stopped one tap before Place order. Cash on Delivery only." |

Capsicum is the planning call's own example (report, flows table). The total is an example; the real one is read off the cart.

### Beat 5. Flow 3: a missed medicine reminder (1:20 to 1:39)

Shot: phone 1's full-screen reminder with the large "Le liya" (taken) button, a timer overlay, phone 3's lock screen with the notification, then the dashboard.

| Who | Says (as spoken; counted) | Native script | On screen (English caption) |
|---|---|---|---|
| App (reminder) | BP ki dawai ka samay ho gaya hai. | BP की दवाई का समय हो गया है। | "Time for your BP medicine." |
| Presenter (VO) | No answer, so it asks again, then alerts the family phone and logs it on the dashboard. The parent sees the same log. | | Timer: "+30 s: asks again", then "+60 s: missed". Caption: "Demo timings. Real use: asks again after 10 minutes, alerts after 20." Phone 3: "Missed medicine: BP ki dawai". Dashboard: the red alert, "missed: 1" and "Log intact". Phone 1: the parent's "Aaj kya kiya" log screen. |

The timings and the alert path come from the plan (Global Constraints, Reminders; Decision 8) and CH-22, CH-24, CH-26, CH-40 and CH-52.

### Beat 6. The close (1:39 to 1:53)

Shot: phone 1 on the home screen in the Parent phone holder's hands, then the end card.

| Who | Says (as spoken; counted) | Native script | On screen |
|---|---|---|---|
| Presenter (VO) | Built for a parent who speaks their own language on the phone they already have, with their child in the loop, and it never touches their money. | | End card: "Co-helper", "[team name]", "Built with Wispr Flow", over a 2 s clip of Flow dictation on the Mac (CH-60). It fits the end card's 2 s allowance, so it adds no time. |

### Timing estimate

| Beat | Runs | Spoken words | Speech at 130 wpm | Allowance | Beat length |
|---|---|---|---|---|---|
| 1. The problem | 0:00 to 0:16 | 33 | 15.2 s | 1.0 s: opening shot | 16.2 s |
| 2. Uber in Hindi | 0:16 to 0:44 | 50 | 23.1 s | 5.0 s: 8 speaker changes, fare screen | 28.1 s |
| 3. Same request in Tamil | 0:44 to 0:57 | 20 | 9.2 s | 3.0 s: 2 speaker changes, long Tamil words | 12.2 s |
| 4. Grocery, Cash on Delivery | 0:57 to 1:20 | 42 | 19.4 s | 4.0 s: 6 speaker changes, cart screen | 23.4 s |
| 5. Missed reminder | 1:20 to 1:39 | 31 | 14.3 s | 4.5 s: 1 speaker change, family phone and dashboard shots | 18.8 s |
| 6. Close | 1:39 to 1:53 | 27 | 12.5 s | 2.0 s: end card | 14.5 s |
| **Total** | **0:00 to 1:53** | **203** | **93.7 s** | **19.5 s** | **113.2 s (1:53)** |

> **PENDING (needs a human):** read the whole script aloud once against a timer, with the app's lines read at their real pace (or played from a test run), and trim until it fits in 2:00. Write the measured time here: `[ m:ss ]`.

**Trim log.** The first draft ran 249 spoken words, an estimated 2:15. To reach 1:53:

- Beat 1 lost "from the family WhatsApp group" and "'Hey Google' couldn't do it". Both stay in the live opening.
- Beat 3's Gemini contrast moved from narration to an optional caption.
- Beat 4 lost the request read-back and its yes. The cart read-back does the same job, and the cut is labelled on screen.
- The narration in beats 2, 4 and 5 was shortened.

**If the read-aloud runs over 2:00, cut in this order:**

1. Beat 4: the second-yes exchange (7 words and 2 speaker changes, about 4 s), labelled "second yes cut for time".
2. Beat 5: "The parent sees the same log." (6 words, about 3 s). Keep the shot of the parent's log screen.
3. Beat 2: the read-back exchange (7 words and 2 speaker changes, about 4 s), labelled "read-back cut for time".

Never cut the two numbers, the Tamil moment, the family phone shot or the close.

### Editing rules (with CH-62)

- Real runs only, on the team's phones, with rehearsal mode on for every booking and order. No mock-ups.
- Cutting between steps is fine. Mark any sped-up footage on screen (for example "2x"), so nothing looks faster than it was.
- English captions under every Hindi and Tamil line, and a source under each number.
- No real names, phone numbers, addresses or OTPs on screen; blur anything that slips in. The saved place, the staged form and the reminder label are demo content.
- No Flow bubble on the POCO F1, or on any phone below Android 13. Flow is shown on the Mac only.

## 3. Live finale script

The same three flows and the Tamil moment, plus the optional scam check, run live on the team's phones.

> **CH-54 is not built yet.** The fallback cues below follow its planned ladder: Level 0 the agent, Level 1 the scripted flow, Level 3 laptop ADB mode, Level 4 the video. Re-check them when CH-54 writes `docs/research/integration/CH-54.md` and names the finale's default level.

### Roles and devices

| Role | Holds | Job |
|---|---|---|
| Presenter | The laptop: phone 1's family dashboard, a second tab with phone 2's dashboard, the scrcpy mirror of phone 1, the backup video and the Level 3 tool | Talks to the judges, switches the projector between the phone mirror and the dashboard, and calls every fallback out loud |
| Parent phone holder | Phone 1, the parent phone, mirrored to the projector. Phone 2, the spare parent phone set up the same way, in a pocket | Speaks the parent's lines and taps only the buttons the script names |
| Family phone holder | Phone 3, in family mode and joined to phone 1's family | Raises phone 3 to the judges when it buzzes and reads the notification out |

If only two people present, the Presenter also holds phone 3. CH-58 prepares the phones. Its list names a Samsung and a Xiaomi or Redmi (or another Indian-market brand) for phones 1 and 2, and phone 3 can be any phone running Co-helper in family mode. The team's demo phone is a POCO F1 on Android 10 (MIUI 12): it runs Co-helper and the Uber and grocery flows, but not Wispr Flow.

**Where Flow appears live: on the Mac only.** If a judge asks how the team used Wispr Flow (`judge-qa.md`, row 15), the Presenter shows it on the Mac: the CH-60 evidence pack, or a sentence dictated live into a text editor. No phone shows the Flow bubble, because it needs Android 13 or later and the POCO F1 runs Android 10.

### Fallback ladder (CH-54, planned)

| Level | What runs | Covers | How to switch | Presenter says |
|---|---|---|---|---|
| 1 (start here) | The scripted flows, the plan's default for the demo tasks (plan, Decision 3) | Uber, grocery, scam check | Nothing to switch | Nothing |
| 0 | The general agent loop | Rides only, through CH-54's "Use AI agent for rides" setting | Setup, then Safety, then turn on "Use AI agent for rides" (CH-23), then ask again | "Same ride, now with the general agent instead of the scripted flow." |
| 3 | Laptop "developer mode": Mobilerun or mobile-use drives phone 1 over ADB, mirrored by scrcpy | Any flow | Start the Level 3 tool on the laptop (CH-54 records the command) | "This is developer mode: a laptop agent is driving the phone over USB, not the Co-helper app." |
| 4 | The backup video | Any flow | Play that beat from the backup file (start times are in the timing table; update them from the final cut) | "Here is the same flow, recorded on this phone." |

Go down the ladder in this order: Level 1, then Level 0 for a ride, then Level 3, then Level 4. The report's Level 2 (guided mode) is not on CH-54's ladder and no card builds it, so it is not used here.

Two fallbacks sit beside the ladder:

- **The spare phone.** When phone 1 itself fails (it speaks the "service off" phrase, crashes, freezes or runs out of battery), carry on with phone 2 at the same level. Caveat: `/pair` creates a new family for every parent phone (CH-34), and a family phone joins only one family (CH-26), so phone 3 and phone 1's dashboard will not show phone 2's events. Show phone 2's dashboard tab instead, unless CH-58 joins a second family phone to phone 2.
- **Alerts.** If a push notification is late, the dashboard shows the same event, because it polls every 2 s (plan, Decision 4).

### Before the slot

The full list is CH-58's `docs/pitch/demo-checklist.md`. These items change how the script runs:

- Phones 1 and 2: rehearsal mode on, spending cap ₹1,500, demo timings on, and "Use AI agent for rides" off (CH-23, Safety screen). Never demo with rehearsal off: the second yes would send a real driver or rider.
- Phones 1 and 2: the setup checklist is all green (the accessibility service is on), Uber and the grocery app are logged in, Cash and Cash on Delivery work at the venue address, and the volume is up.
- Phone 3: family mode, joined to phone 1's family, notifications on with sound.
- Laptop: phone 1's dashboard open, phone 2's dashboard in a second tab, phone 1 mirrored, the backup video paused at 0:00, and the Level 3 tool ready.
- The Mac: Wispr Flow signed in and the CH-60 evidence pack open, for the Flow question.
- Phone 1: the staged scam message from CH-55 ready to share, with its `example.com` link (never a real scam link).
- No real names, phone numbers or addresses on any screen (CH-58's privacy pass).

### Cues that apply at every step

**The Presenter talks only while the banner is moving or after the app's last line.** From the moment the app asks a question until the parent has answered, everyone near phone 1 stays silent, or the phone may hear the Presenter instead of the parent.

| If this happens | Do this | Presenter says |
|---|---|---|
| The mic does not react | Tap the mic once more | Nothing |
| The app speaks the "service off" phrase (CH-15) | Do not fix it on stage. Switch to phone 2 at the same level | "Let's use our second phone." |
| The read-back is wrong | Tap Misheard ("Galat suna") and say the line again, slowly, as a full sentence. After a second miss, type the request into the home text box with the phone's keyboard, which takes the same path (CH-15). Not with the Flow bubble: it cannot run on the Android 10 POCO F1 | "It always asks before acting, so a mishearing costs nothing." |
| No reply, and the network phrase within about 20 s (plan, Review Focus 3) | Check the hotspot or venue Wi-Fi and retry once, then go to Level 4 for this flow | "The network dropped. Here is the same flow, recorded on this phone." |
| The app does a wrong step | Press the stop button, or answer "Ruko" when it asks: it stops at once (plan, Global Constraints) | "One word or one button stops it." |

### Run of show

**L0. Opening (about 40 s). Projector: phone 1's home screen.**

Presenter: "One of our parents struggled with a Google Form from the family WhatsApp group, and 'Hey Google' couldn't do it. In 2022, India had 149 million people aged sixty and over, and in 2025 seniors lost ₹4,005 crore to cyber fraud. Co-helper lets a parent ask in their own language, does the task in the apps already on their phone, asks twice before anything is booked, never touches money, and shows the family every step. Everything today runs live on this phone in rehearsal mode, which stops one tap before a real booking."

(The story: the report, from the planning call. The numbers: India Ageing Report 2023; Asianet Newsable.)

**L1. Flow 1: an Uber ride in Hindi (allow about 75 s). Projector: phone 1.**

1. Parent phone holder taps the big mic and says: "Hanuman Mandir ke liye auto bula do." Use the saved place's label exactly as it was set up.
2. The app reads it back in Hindi. Parent phone holder: "Haan."
3. Uber opens with the drop filled in, picks the auto and checks Cash. Presenter: "It repeated the request back first. Now the banner shows each step, and the yellow box shows where it will tap next."
4. The app reads out the fare and arrival time and asks. Parent phone holder: "Haan." It asks again. Parent phone holder: "Haan."
5. The app says "Abhyaas poora hua." Presenter: "Two yeses, and it stopped one tap before Request because rehearsal mode is on. In real use the second yes books the ride, paid in cash."

If it breaks here:

- Uber does not open, the banner stalls for more than 12 s, or the app says to try again (the flow's 12 s wait, CH-18): retry once at Level 1, then switch to Level 0, then Level 3, then Level 4.
- The app says Cash is not available: do not retry. Presenter: "Uber didn't offer Cash here, so it stopped. It never pays any other way."
- A popup covers Uber: the flow dismisses one by itself (CH-18). If it stays, press stop and retry once.

**L2. The same request in Tamil (allow about 30 s). Projector: phone 1.**

1. Presenter: "Now the same request in Tamil."
2. Parent phone holder taps the mic and says: "Hanuman mandirukku auto vendum." (ஹனுமான் மந்திருக்கு ஆட்டோ வேண்டும்.)
3. The app reads it back in Tamil. Parent phone holder taps the **No** button (a button, so the answer cannot be misheard). The app answers in Tamil, and nothing is booked.
4. Presenter: "It answered in Tamil, because it replies in whatever language it hears. Google's own help page says Gemini's screen automation works only in English, Japanese, Korean and Spanish." (Google Help)

If it breaks here:

- The reply comes back in the wrong language: tap No and say the line once more as a full sentence, because utterances under two seconds are the hardest to recognise (Voice of India benchmark, arXiv 2604.19151). After a second miss, use the Bengali line or play beat 3 of the video (Level 4).

**L3. Flow 2: Cash on Delivery groceries (allow about 75 s). Projector: phone 1.**

1. Parent phone holder taps the mic and says: "Ek kilo shimla mirch mangwa do."
2. The app reads it back in Hindi. Parent phone holder: "Haan."
3. Blinkit (or Zepto) opens, searches, adds the item, opens the cart and checks Cash on Delivery. Presenter: "It searches, adds the capsicum, opens the cart and makes sure the payment is Cash on Delivery. If Cash on Delivery isn't offered, it stops."
4. The app reads the cart and the total back and asks. Parent phone holder: "Haan." It asks again. Parent phone holder: "Haan."
5. The app says "Abhyaas poora hua." Presenter: "It read the cart back and asked twice, and in rehearsal it stops one tap before Place order."

If it breaks here:

- The grocery app stalls for more than 12 s, or the app says to try again: retry once at Level 1, then Level 3, then Level 4. CH-54's Level 0 switch covers rides only.
- The app says Cash on Delivery is not available: do not retry. Presenter: "Cash on Delivery isn't offered at this address, so it stopped before ordering. That rule lives in code, not in the AI."
- A payment, PIN or OTP screen appears: the rules engine blocks it and alerts the family (high risk, plan, Decision 9). Presenter: "It reached a payment screen and stopped, and the family has just been told." Show the dashboard.
- The cart read-back is wrong: Parent phone holder taps No, and nothing is ordered. Presenter: "If it's wrong, one 'no' and nothing happens."

**L4. Optional scam check (allow about 45 s). Run it only if CH-55 passed on phone 1; otherwise skip it. Projector: phone 1.**

1. Parent phone holder opens the staged message (CH-55: "Your KYC is pending. Your account will be blocked today. Update now: http://kyc-update.example.com") and shares it to Co-helper.
2. The app answers in Hindi, as in the fixture `contracts/fixtures/understand.response.scam-hi.json`: "Yeh message dhokha lagta hai. Kisi ko OTP mat bataiye, link mat kholiye. Paise kat gaye hon to 1930 par phone kijiye." ("This message looks like a fraud. Don't tell anyone the OTP, and don't open the link. If money was taken, call 1930.")
3. Phone 3 buzzes with the scam alert. Family phone holder raises it.
4. The app offers to call 1930. Parent phone holder: "Nahi." A "haan" would only open the dialer with 1930 for the parent to press call (CH-21); on stage, say no.
5. Presenter: "In 2025, seniors filed 1,03,488 cyber-fraud complaints, and only 8% of older adults know how to report fraud." (Asianet Newsable; Ideas for India)

If it breaks here:

- Co-helper is not in the share sheet: skip this step.
- No verdict within about 20 s: the app speaks the network phrase and then the safe advice (CH-21). Presenter: "Even offline, it gives the safe advice."
- Phone 3 does not buzz within 10 s (CH-55's target): show the alert on the dashboard.

**L5. Flow 3: a missed medicine reminder (allow about 2 min 15 s). Projector: the dashboard, then phone 1, then the dashboard.**

1. Projector to the dashboard. Out of the projector's view, the Parent phone holder long-presses the title on Co-helper's home screen to open Debug (CH-15), taps "Fire test reminder in 1 min (demo timings)" (CH-22), and returns to the home screen.
2. While the minute runs (about 45 s), the Presenter walks through the dashboard: "This is the family's view of the last few minutes: the ride and the order, step by step, with what was asked, what was read back, both yeses and the rehearsal stop. 'Log intact' means every step is chained to the one before, so any later edit would show up here. The parent sees the same log on their own phone, under 'Aaj kya kiya'. And the family gets a notification only for risks: a missed medicine, a blocked payment, a likely scam." If time is left: "15.7% of people aged 60 and over have difficulty taking medication." (LASI)
3. When it fires, projector to phone 1. Phone 1 speaks the reminder in Hindi and shows the large "Le liya" button (or a heads-up notification, depending on the phone; CH-22). From now on nobody touches phone 1. Presenter: "Medicine time. Say the parent is busy and doesn't answer."
4. About 30 s later it asks again. Presenter: "It asks again. In real use that comes after 10 minutes, and the alert after 20; we've shortened both for the demo."
5. About 30 s after that, it logs the missed dose. Phone 3 buzzes ("Missed medicine: BP ki dawai"), and the Family phone holder raises it and reads it out. Projector to the dashboard: the red alert and "missed: 1".
6. Presenter: "The family heard about it within seconds, and nobody had to watch a screen."

If it breaks here:

- The reminder has not fired 10 s after the minute: play beat 5 of the video (Level 4). Presenter: "Here is the recorded run on this phone."
- Someone tapped "Le liya": Presenter: "And when the parent takes it, nobody is disturbed." Then play beat 5 of the video for the missed path.
- Phone 3 does not buzz within 10 s of the missed dose (CH-52's target): point at the red row on the dashboard. Presenter: "The dashboard already has it; the notification is on its way."
- The dashboard does not update: refresh once, then go to Level 4.

**L6. Close (about 20 s).**

Presenter, using the report's recommended line: "Gemini, Siri and dots are built for a fluent English-speaking owner on a new phone. Ours is built for a parent who speaks Hindi, Tamil, Bengali or any other Indian language, on the phone they already have, with their child in the loop, and it never touches their money." Then take questions, with `judge-qa.md` to hand.

### Length and what to drop

Planning estimate, not a timed run: opening 40 s, flow 1 75 s, Tamil 30 s, flow 2 75 s, scam check 45 s, flow 3 2:15, close 20 s. That is about **7:00 with the scam check and 6:15 without it**. Replace these numbers with CH-58's timed rehearsals. The finale's slot length is not in the docs, so if the slot is shorter, drop in this order:

1. The scam check (about 6:15 left).
2. Flow 3 live: play beat 5 of the video instead (about 4:20 left).
3. Flow 2 live: play beat 4 of the video instead (about 3:30 left).

Keep flow 1 and the Tamil moment live in every version.

### Open items for other cards

- CH-54: name the finale's default level, confirm the rides switch on phone 1, and record the Level 3 command.
- CH-58: decide how the spare phone reaches the family (a second family phone joined to phone 2, or phone 2's dashboard tab alone).
- CH-53: native review of the Tamil and Bengali lines, and which of the two passes on the real phone.
- CH-62: replace the beat start times with the final cut's.
- CH-60: a 2 s clip of Flow dictation on the Mac for the end card.

## 4. Sources

| Fact used here | Where it is in the report | Source the report names |
|---|---|---|
| 149 million people aged 60 and over in India in 2022 | "The product is a consent-first co-helper...", the evidence paragraph | [India Ageing Report 2023](https://india.unfpa.org/sites/default/files/pub-pdf/iar_2023_rgb_web.pdf) |
| Seniors lost ₹4,005 crore to cyber fraud in 2025, across 1,03,488 complaints | The verdict table's "Scam guard" row; the last row of the Play Store rebuttals | [Asianet Newsable](https://newsable.asianetnews.com/india/senior-citizens-women-lost-rs-7-769-crore-to-cyber-fraud-in-2025-articleshow-u9oad8w) |
| Only 8% of older adults know how to report fraud | The verdict table's "Scam guard" row | [Ideas for India](https://www.ideasforindia.in/topics/governance/making-indias-digital-public-infrastructure-work-for-older-citizens) |
| 15.7% of people aged 60 and over have difficulty taking medication | The verdict table's reminders row | [LASI](https://iipsindia.ac.in/sites/default/files/LASI_India_Executive_Summary_0.pdf) |
| Gemini's screen automation works only in English, Japanese, Korean and Spanish | "Gemini's own help page answers the judges' hardest question" | [Google Help](https://support.google.com/gemini/answer/16940971?hl=en) |
| ElevenLabs Scribe word error rate: 7.7 in Hindi, 20.4 in Tamil | "Sarvam recognises Indian languages best...", the benchmark table | [Voice of India benchmark, arXiv 2604.19151](https://arxiv.org/html/2604.19151v4) |
| Utterances under two seconds are the hardest to recognise | The same section | [arXiv 2604.19151](https://arxiv.org/html/2604.19151v4) |
| Wispr Flow on Android is a floating bubble that needs Android 13 or later | "Wispr Flow belongs in the build process and a text field..." | [TechCrunch](https://techcrunch.com/2026/02/23/wispr-flow-launches-an-android-app-for-ai-powered-dictation); [Wispr](https://wisprflow.ai/android) |
| A teammate's parent struggled with a Google Form from a WhatsApp group, and "Hey Google" could not do it | "The product is a consent-first co-helper...", second paragraph | The planning call (`docs/trascript.md`) |
| Capsicum as the grocery example | "Three rehearsed flows, not nine...", the flows table | The planning call |
| The live close | "Gemini's own help page...", the recommended one-line answer | The report itself |

Product behaviour comes from the plan (Global Constraints; Decisions 3, 4, 8, 9 and 10; Review Focus 3) and these cards: CH-12 (banner, buttons), CH-15 (read-back, Misheard, text box, debug long-press), CH-16 (two yeses), CH-18 and CH-19 (the flows and their 12 s waits), CH-21 and CH-55 (scam check), CH-22 and CH-52 (reminders), CH-23 (Safety screen), CH-24 (parent log), CH-26 and CH-34 (family phone, pairing), CH-40 (dashboard), CH-50 (saved place), CH-53 (language lines), CH-54 (ladder), CH-58 (phones) and CH-62 (video rules).
