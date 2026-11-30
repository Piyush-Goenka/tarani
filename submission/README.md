# Tarani Round 2 submission

**Theme** · Everyday access for all

| Submission item | Where to get it |
| --- | --- |
| Public codebase | [Piyush-Goenka/tarani](https://github.com/Piyush-Goenka/tarani) |
| Docker demo | Run `docker compose up --build` from the repo and open [localhost:3000](http://localhost:3000). The [sample family dashboard](http://localhost:3000/dashboard/?key=demo) is included. |
| Idea deck | [Sahay idea deck (PDF)](sahay-idea-deck.pdf), source in [deck-bharat/](deck-bharat/deck.html) |
| Walkthrough video | Record the Android flow below and upload the finished video to YouTube as public or unlisted. The limit is 3 minutes. |

The Round 2 dashboard lists the submission cutoff as 30 November at 11:59 p.m. and asks teams to keep links available through 2 December. [Round 2 dashboard](https://hackos.scaler.com/wispr/dashboard.html)

## Before recording

- Install the [debug APK](../README.md#3-android-app-the-parents-phone-and-family-phones) on an Android 10+ test phone. Enable microphone and accessibility permissions. For the ride, install and sign in to Uber on the same phone, check that it offers a cash ride, and use a public test destination such as Hanuman Mandir. Keep Tarani in rehearsal mode.
- Configure Supabase with a model key and speech-provider credentials, set the same pairing app key in the backend and Android build, and pair a test family. The Android rehearsal needs speech recognition, intent detection and a spoken reply. A local backend can be reached over `adb reverse tcp:54321 tcp:54321` when the debug build uses `http://127.0.0.1:54321/functions/v1`. See the [backend setup](../README.md#2-backend-supabase).
- Open the test family's private dashboard link on the recording laptop. Keep the pairing code, dashboard view key and any personal details out of the recording. If you include push alerts, join a second test phone in family mode and check Firebase delivery first.
- Do one full dry run and play back a short sound check. Preserve the recorded request and Tarani's replies under the face-camera narration. The public website and sample dashboard use example data and can serve as separate cutaways.

## Recording order

| Time | Record | Narration cue |
| --- | --- | --- |
| 0:00–0:15 | Tarani home screen and large mic button | An older parent can ask for an everyday errand in the language they use at home. |
| 0:15–1:10 | Start the mic and say “Hanuman Mandir jaana hai, ek auto bula do.” Capture the spoken read-back, then say “haan”. Show Uber opening and the cash fare appearing. | Leave the original audio audible. Point out the destination and the cash fare. |
| 1:10–1:40 | Capture both final confirmations and the rehearsal outcome. | Explain that every consequential action needs two confirmations and rehearsal stops before the actual booking. |
| 1:40–2:05 | Show the real test family's event and the log integrity badge. | Explain what the family can see. If you show the sample feed, introduce it as sample data. |
| 2:05–2:20 | End card with Tarani and the project links. | Mention the Android prototype, the web walkthrough and the Everyday access for all theme. |
