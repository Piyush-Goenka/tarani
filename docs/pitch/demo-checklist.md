# Co-helper finale rehearsal checklist

Rehearsal date ____________________  APK build ____________________  Finale slot (mm:ss) __________

Use the [live finale script (CH-61)](demo-script.md). Before timing, review the latest results for [groceries (CH-51)](../board/tasks/CH-51-grocery-on-phone.md), [reminder escalation (CH-52)](../board/tasks/CH-52-reminder-escalation-e2e.md), and [languages (CH-53)](../board/tasks/CH-53-multilingual-e2e-and-phrases.md). Use device labels in these notes and keep pairing codes and dashboard keys private.

## Parent phones

Phone 1 (Samsung) model / Android version ______________________________

Phone 2 (Xiaomi, Redmi, or other spare) model / Android version ______________________________

Tick each row separately for the primary and spare.

| Check | Phone 1 | Phone 2 |
| --- | :---: | :---: |
| Install the same demo APK over ADB. | ☐ | ☐ |
| Enable the Co-helper accessibility service. Allow restricted settings if the device requires it. | ☐ | ☐ |
| Allow microphone access and notifications. Test speech and turn up media volume. | ☐ | ☐ |
| Allow exact alarms where the OS exposes a permission. Confirm the reminder can be scheduled. | ☐ | ☐ |
| Set battery use to Unrestricted and enable OEM autostart where needed. On the Android 10 POCO F1, enable MIUI Autostart and choose No restrictions in battery saver. | ☐ | ☐ |
| Log in to Uber and the chosen grocery app. Set the demo address, then confirm Uber Cash and grocery Cash on Delivery are available there. | ☐ | ☐ |
| Set up the saved places and demo medicine reminder. | ☐ | ☐ |
| Turn rehearsal mode and demo timings on. Confirm the ₹1,500 cap and set the tested ride execution level. | ☐ | ☐ |
| Pair the phone and verify that its own family dashboard receives a test event. | ☐ | ☐ |
| Charge the phone, confirm the demo network works, and return to Co-helper's home screen. | ☐ | ☐ |

Keep rehearsal mode on throughout every ride and grocery run. Verify the stop before Uber **Request** and grocery **Place order**.

## Family phone and laptop

- [ ] Install Co-helper on phone 3, choose family mode, and join phone 1's family with its pair code.
- [ ] Allow notifications, enable alert sound, and set phone 3's battery use to Unrestricted. Test an alert with the app closed and tap it to open the family view.
- [ ] Confirm phone 2's alert route. Use its own dashboard tab when only phone 3 is available. If there is another family phone, join it to phone 2 and test its push.
- [ ] Open the live `dashboard_url` for each paired parent phone in a separate tab. Check that each tab shows the matching phone's activity, then hide the address bar before projection or recording.
- [ ] Start scrcpy over USB for phone 1, and verify that the same cable and mirror setup work with phone 2. Check the projector switch between the mirror and dashboard.
- [ ] Open the backup video from the laptop desktop. Verify picture, audio and offline playback, and note the cue times for the final cut.
- [ ] Save the verified laptop ADB fallback command from [CH-54](../board/tasks/CH-54-agent-loop-on-phone.md) where the presenter can reach it.
- [ ] On the Mac, sign in to Wispr Flow and open the [CH-60 evidence pack](wispr-flow-evidence.md).

Phone 2 alert route / device label ________________________________________

## Four timed runs

Run the live script twice on each phone, from opening to close. Time the whole run. Start each run on the home screen, reset the cart and demo reminder state, and recheck rehearsal mode. Check the Hindi Uber flow, Tamil repeat (or the Bengali line verified in CH-53), Cash on Delivery groceries, and the missed reminder with its family or dashboard cue. Include the scam check only if CH-55 passed for that phone and the slot allows it. Use the staged message with its `example.com` link.

In the result column, mark each flow pass, fallback, or fail. For a fallback or failure, write which beat, what happened, and which route the presenter used. Note scheduled, repeat, missed, and family push times if the reminder is late.

| Done | Device | Run | Total (mm:ss) | Ride / language / groceries / missed reminder | Fallback or failure notes |
| :---: | --- | --- | --- | --- | --- |
| ☐ | Phone 1 | 1 | _____ | ___________________ | ___________________ |
| ☐ | Phone 1 | 2 | _____ | ___________________ | ___________________ |
| ☐ | Phone 2 | 1 | _____ | ___________________ | ___________________ |
| ☐ | Phone 2 | 2 | _____ | ___________________ | ___________________ |

- [ ] Log two clean runs on each phone. After a change, time any replacement run and retain the earlier failure notes.
- [ ] Give the measured times and any skipped beats to the CH-61 script owner.

## Fallback drills

- [ ] **Level 1 → Level 0 (rides):** Start the scripted ride at Level 1, switch to the general agent in Safety, and retry the ride in rehearsal mode. Restore the finale's tested default afterward.
- [ ] **Level 3 (laptop ADB):** Start the confirmed CH-54 command, show the scrcpy mirror, and have the presenter identify laptop developer mode aloud.
- [ ] **Level 4 (video):** Switch to the local backup and start the correct beat with working audio.
- [ ] **Spare phone:** Move the mirror to phone 2 and open its dashboard tab. Rehearse showing that tab if the family push is late or the spare has no joined family phone.

Finale default level __________  Video cue times ________________________________________

## Backend and privacy

- [ ] Before 13 December, confirm the Supabase project is active and record its availability plan and owner. Choose a scheduled manual check, a daily digest already verified in production, or an upgrade.
- [ ] Before the finale slot, run a live dashboard refresh for both phones and confirm a test alert from the primary reaches the family phone. Record the time and result.
- [ ] Review every phone screen, dashboard tab, projector view, notification and backup clip that will be shown or recorded. Use demo names and addresses, and hide real names, phone numbers, addresses, one-time passwords, pairing codes and dashboard keys.
- [ ] Print or save this checklist with the run results for the finale.

Backend plan / owner / next check ________________________________________

Final backend check time / result ________________________________________
