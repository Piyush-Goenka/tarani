# Flow evidence files

Screenshots and screen recordings behind the Wispr Flow evidence log, [`../wispr-flow-evidence.md`](../wispr-flow-evidence.md) (board card CH-60). Every file here must pass the personal-data checklist below before it is saved, and every file needs a row in the log.

## Naming convention

| What | File name | Example |
|---|---|---|
| Daily screenshot of Flow's usage or insights view (card step 3) | `YYYY-MM-DD-<name>.png` | `2026-11-28-laptop-1.png` |
| Dictation demo, 60 to 90 seconds (card step 4) | `dictation-demo.mp4` | |
| Android bubble demo, recorded during CH-53 step 7 (card step 5) | `android-bubble-demo.mp4` | |
| Any other evidence image | `YYYY-MM-DD-<card id>-<what>.png` | `2026-11-28-ch-15-dictated-prompt.png` |

- `YYYY-MM-DD` is the local date the screenshot was taken.
- `<name>` is the label of the device the screenshot was taken on, in lowercase with hyphens: `laptop-1`, `laptop-2`, `phone-1`, `phone-2`. It is never a person's name, a user name or an email.
- A second screenshot from the same device on the same day ends in `-2`, then `-3`: `2026-11-28-laptop-1-2.png`.
- Use lowercase letters, digits and hyphens only, with no spaces.
- Screenshots are PNG and clips are MP4. If a recorder saves another format (macOS saves screen recordings as .mov), convert the file, or change its name in the log so the two match.
- Clips can be large, and GitHub rejects files over 100 MB. If a clip is too big to commit, compress it or upload it where the submission allows, and put the link in its log row.

## Before you record or take a screenshot

- [ ] Turn on Do Not Disturb (or Focus) on the laptop and the phone, so no notification banner or message preview appears.
- [ ] Close mail, chat, messaging, calendar and password-manager windows, and every browser tab you do not need.
- [ ] Use sample data only. Dictate prompts and requests with placeholders (Phone 1, "the temple"), never a real name, phone number or address.

## Before you save an image or clip

Look at the whole frame: the corners, the menu bar or status bar, window titles and browser tabs. For a clip, watch it from start to end and pause at every scene change.

- [ ] **Emails:** none visible, including in account menus, profile badges, sign-in banners, browser tabs and git output.
- [ ] **Names:** no real person's name, including teammates, family and contacts, an account's display name, git author lines, and the computer's user name in file paths (`/Users/<name>/...`) or terminal prompts (`user@host`). Coding agent and terminal windows often show the working-directory path.
- [ ] **Phone numbers:** none, including in contacts, dialers, call logs and chat headers.
- [ ] **Notifications:** no notification banner, message preview or lock-screen content in any frame.
- [ ] **Addresses:** no home or delivery address, and no saved place from a maps or ride app.
- [ ] **Keys and codes:** no API keys or tokens, no contents of `.env` or `secrets.properties`, no OTPs, and no pairing or family-join QR codes.
- [ ] **Dictated text:** read every line of dictated text in the frame, since it can hold a name or number said aloud.
- [ ] **Camera footage:** if a clip was filmed with a phone camera instead of screen-recorded, remove its location metadata.

If anything shows, retake the screenshot or clip with a clean screen. If you cannot retake it, crop the item out or cover it with a solid box (blur can sometimes be reversed), then check the file again.

After the check, set the file's "Personal data checked" cell in the log to `yes, <teammate-a or teammate-b>, <YYYY-MM-DD>`.
