# Wispr Flow evidence log

Running log for board card CH-60. It collects the proof that Co-helper was built by voice with Wispr Flow: which devices run Flow, which board cards were driven mainly by voice, how many words the team dictated each day, and two screen recordings. The screenshots and clips live in [`flow-evidence/`](flow-evidence/), whose [README](flow-evidence/README.md) holds the naming convention and the personal-data checklist. Section 5 is the draft of the "How we used Wispr Flow" section for the root README and the submission.

> Status: scaffolding. Every placeholder in backticks below (`<...>`) stays until a teammate fills it in from a real device, screenshot or recording.

## Rules for this log

- Write down only what a device, a screenshot or a recording shows. Copy each word count exactly as Flow's insights view shows it. Never estimate, round up, or include a figure that no screenshot shows: a sister Wispr hackathon (WeMakeDevs) confirmed its winners' numbers with Wispr.
- Name devices by label (Laptop 1, Phone 1) and people as teammate-a or teammate-b, as on the board. No real names, emails or phone numbers in this file or in any file it lists.
- Run the personal-data checklist in [`flow-evidence/README.md`](flow-evidence/README.md) on every image and clip before saving it. Then set that file's "Personal data checked" cell to `yes, <teammate>, <YYYY-MM-DD>`. A file whose cell still says `no` is not evidence yet.

## 1. Flow signed in on every device (card step 1)

Flow has to be signed in with the email registered for the hackathon on every laptop and phone the team uses. The planning call already moved one account to it. Tick the boxes once a device is checked, and never write the email itself here.

What the research report says about Flow on Android: it is a floating bubble that inserts dictated text into standard text fields through its own accessibility service, it needs Android 13 or later and an internet connection, and it cannot auto-detect Hinglish, which has to be selected by hand. The plan sets minSdk 29 so the team's Android 10 test phone runs Co-helper, but that phone cannot run Flow: mark any phone below Android 13 as `n/a` here, and record the Android bubble demo (section 4) on a phone with Android 13 or later.

### Laptop 1

- Used by: `<teammate-a or teammate-b>`
- [ ] Flow installed
- [ ] Signed in with the hackathon-registered account
- [ ] Dictation tested in the coding agent's prompt box
- Checked on: `<YYYY-MM-DD>`

### Laptop 2

- Used by: `<teammate-a or teammate-b>`
- [ ] Flow installed
- [ ] Signed in with the hackathon-registered account
- [ ] Dictation tested in the coding agent's prompt box
- Checked on: `<YYYY-MM-DD>`

### Phone 1

- Used by: `<teammate-a or teammate-b>`
- Android version: `<13 or later, or n/a for Flow>`
- [ ] Flow installed
- [ ] Signed in with the hackathon-registered account
- [ ] Flow's accessibility service turned on
- [ ] Dictation language chosen by hand in Flow before dictating Hinglish
- [ ] Flow bubble tested in Co-helper's home text box (CH-53 step 7, once the app is on this phone)
- Checked on: `<YYYY-MM-DD>`

### Phone 2

- Used by: `<teammate-a or teammate-b>`
- Android version: `<13 or later, or n/a for Flow>`
- [ ] Flow installed
- [ ] Signed in with the hackathon-registered account
- [ ] Flow's accessibility service turned on
- [ ] Dictation language chosen by hand in Flow before dictating Hinglish
- [ ] Flow bubble tested in Co-helper's home text box (CH-53 step 7, once the app is on this phone)
- Checked on: `<YYYY-MM-DD>`

Copy a block for any other device the team uses.

## 2. Board cards driven mainly by voice (card step 2)

Dictate prompts, specs and card notes to the coding agents through Flow throughout the build. When most of the instructions behind a card were dictated, add a row keyed by its board card id. List only the cards where that is true. Replace the placeholder row with the first real one.

| Card | Title | Dictated by | What was dictated | Evidence | Personal data checked |
|---|---|---|---|---|---|
| `<CH-XX>` | `<card title>` | `<teammate-a or teammate-b>` | `<prompts, spec or card notes>` | `<image in flow-evidence/, the dictation clip, or a note in the card's Log>` | `<no, or n/a when there is no image>` |

## 3. Daily Flow usage (card step 3)

Each build day, on each device used for dictation:

1. Open Flow's usage or insights view and take a screenshot of it.
2. Run the personal-data checklist, then save the screenshot as `flow-evidence/YYYY-MM-DD-<name>.png`, where `<name>` is the device label in lowercase with hyphens, such as `laptop-1`.
3. Add a row. Copy the word count exactly as the view shows it, and write in Notes which period it covers, as labelled on the screen.

Replace the placeholder row with the first real one.

| Date | Device | Words dictated (per Flow's insights view) | Screenshot file | Personal data checked | Notes |
|---|---|---|---|---|---|
| `<YYYY-MM-DD>` | `<Laptop 1>` | `<N words>` | `flow-evidence/<YYYY-MM-DD>-<name>.png` | `no` | `<period the count covers>` |

## 4. Recordings and evidence files (card steps 3 to 5)

- [ ] Daily usage screenshots: `flow-evidence/YYYY-MM-DD-<name>.png`, at least one per build day, each with a row in section 3.
- [ ] Dictation demo: `flow-evidence/dictation-demo.mp4`, 60 to 90 seconds (card step 4).
- [ ] Android bubble demo: `flow-evidence/android-bubble-demo.mp4`, recorded during CH-53 step 7 (card step 5).

| Clip | Expected file | What it must show | Recorded on (date, device) | Length | Personal data checked |
|---|---|---|---|---|---|
| Dictation demo | `flow-evidence/dictation-demo.mp4` | A real prompt dictated through Flow into the coding agent, then the agent acting on it | `<YYYY-MM-DD, Laptop N>` | `<60 to 90 s>` | `no` |
| Android bubble demo | `flow-evidence/android-bubble-demo.mp4` | The Flow bubble typing a request into Co-helper's home text box | `<YYYY-MM-DD, Phone N>` | `<N s>` | `no` |

**Recording the dictation demo (card step 4)**

1. Turn on Do Not Disturb, close every window the clip does not need, and pick a real prompt the team is about to give a coding agent for a board card.
2. Start the screen recorder with microphone audio on, so the dictation can be heard.
3. Dictate the prompt through Flow into the coding agent's prompt box, send it, and keep recording while the agent starts acting on it.
4. Trim to 60 to 90 seconds, run the personal-data checklist, save the clip as `flow-evidence/dictation-demo.mp4`, and fill in its row. Add the card it served to section 2.

**Recording the Android bubble demo (card step 5, during CH-53 step 7)**

1. Use a phone on Android 13 or later with Flow signed in and its accessibility service on, and Co-helper installed with rehearsal mode on (the default). Turn on Do Not Disturb.
2. If the request will be in Hinglish, choose that language in Flow by hand first, because the Android app does not detect it.
3. Start the phone's screen recorder, open Co-helper, tap the home text box so the Flow bubble appears, and dictate a sample request with no personal data, such as CH-53's "mujhe dawai yaad dilao".
4. Show the text arriving in the box, send it, and stop after Co-helper's reply.
5. Run the personal-data checklist, save the clip as `flow-evidence/android-bubble-demo.mp4`, and fill in its row.
6. The report flagged that Flow and Co-helper's own accessibility service running together was untested. CH-53 records any conflict in its own Log: copy a one-line summary to section 6, and keep Flow optional on the demo phones if they conflict.

**Other evidence images**

Any image that is not a daily usage screenshot, for example a dictated prompt behind a card in section 2.

| File | What it shows | Used in | Personal data checked |
|---|---|---|---|
| `flow-evidence/<YYYY-MM-DD>-<ch-xx>-<what>.png` | `<what it shows>` | `<section 2, CH-XX>` | `no` |

## 5. Draft: "How we used Wispr Flow" (card step 6)

For the root README (CH-63) and the submission text. Before publishing, fill every placeholder from sections 1 to 4, turn the paths into links, and use the heading at the README's own level. For the submission form, paste the same lines as plain text.

<!-- draft start -->
### How we used Wispr Flow

- We built Co-helper by voice: we dictated prompts, specs and board card notes to our coding agents through Wispr Flow, `<N words>` over `<N days>` on `<N laptops>`.
- `<N cards>` out of `<M>` on our build board were driven mainly by voice. The card list, a screenshot of Flow's insights for each build day and a screen recording of a dictated prompt turning into agent work (`<N seconds>`) are in `docs/pitch/wispr-flow-evidence.md`.
- Flow works inside Co-helper too: the parent's home screen has a plain text field where a request can be typed or dictated with Flow, and that text goes through the same path as a spoken request (clip: `docs/pitch/flow-evidence/android-bubble-demo.mp4`).
- On Android, Flow is a floating bubble, not a keyboard: it types into standard text fields through its own accessibility service, so Co-helper's text field needs no Flow-specific code. The bubble needs Android 13 or later.
- Nothing in Co-helper depends on the Flow API. The big mic button runs Co-helper's own speech pipeline, which detects the parent's language on every request and replies in it.
<!-- draft end -->

**Filling in the placeholders**

| Placeholder | Take it from |
|---|---|
| `<N words>` | Section 3, using only figures the screenshots show |
| `<N days>` | Section 3: the number of distinct dates |
| `<N laptops>` | Section 1: laptop blocks with every box ticked |
| `<N cards>` | Section 2: the number of rows |
| `<M>` | The total number of cards, from the Progress line at the top of `docs/board/BOARD.md` |
| `<N seconds>` | Section 4: the length of `dictation-demo.mp4` |

- Lines 1 and 2 stand only as far as sections 1 to 4 back them. If the evidence is thinner, cut those lines down to what it shows.
- Line 3 states what the plan designs (CH-15 builds the field). Confirm it against the CH-53 step 7 result before publishing, and drop the clip reference if the clip does not exist.

**Where each line comes from**

- Lines 1 and 2: this log, sections 1 to 4.
- Line 3: the plan's Global Constraints ("a plain text field accepts Flow dictation, and nothing depends on the Flow API") and card CH-15 (the home screen text field with the Flow hint, and the test `typedTextUsesSamePath`).
- Line 4: the research report's Wispr Flow section: Flow on Android is "a floating bubble" that "inserts dictated text into standard text fields through its own Accessibility service, and needs Android 13 or later".
- Line 5: the plan's Global Constraints (Wispr Flow, Language). The report adds why nothing can depend on the API: it is "only available by exclusive access" to organisations the Flow team approves, and no public Android SDK or system hook lets another app trigger Flow.

**Claims to avoid**, because the report contradicts them or nothing backs them:

- That parents use Flow through Co-helper's mic button, or that Co-helper calls or embeds Flow.
- That the Flow bubble detects the parent's language on Android: the report found Hinglish has to be selected by hand there.
- Any word, day or card count that sections 1 to 4 do not show.

## 6. Running notes

Dated notes that do not fit a table, such as the CH-53 step 7 result. Replace the placeholder line with the first real note.

- `<YYYY-MM-DD>`: `<note>`
