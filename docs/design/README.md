# Co-helper UI design

Working HTML designs of every screen, made on 2026-11-28. The chosen colours are **Makhan**: butter yellow with soft charcoal on a light background. Use these files as the spec when restyling the Android app, the website and the family dashboard.

## Open these

| File | What it is |
|---|---|
| `ui-samples/index.html` | Every screen in one page: 50 phone screens, the family view on the web and the website. Each picture opens the live page. |
| `ui-samples/app.html` | The parent's phone, interactive. Tap the mic and it runs the whole ride, grocery, reminder or scam-check flow, in Hindi, Bangla, Tamil or English, day or night. |
| `ui-samples/parent-more.html` | The parent app's 7 setup steps and its other screens (typing, today's log, blocked by the cap, payment guard, didn't hear, offline, metro route, helplines). |
| `ui-samples/family-app.html` | The family app (same APK in family mode): join, alerts, following a task live, lock screen, daily summary, full log with the chain check. |
| `ui-samples/dashboard.html` | The family view in a browser. Checks the real SHA-256 chain of the demo fixture; "Try changing entry #8" breaks it. |
| `ui-samples/website.html` | The landing page. The hero phone books an auto on its own. |
| `ui-samples/palettes.html` | Makhan beside the three other light options that were considered. |

Every page has a Colours switch in the bottom-left corner. Add `?palette=makhan` to force the chosen set. The pages load the Anek fonts from Google Fonts, so they need internet.

## Colours (Makhan)

| Role | Token | Value |
|---|---|---|
| Page background | `--chuna` | `#fbfaf6` |
| Cards | `--surface` / `--surface-2` | `#ffffff` / `#f4f2ec` |
| Lines | `--line` | `#e6e3da` |
| Text | `--ink` / `--ink-2` / `--ink-3` | `#24221e` / `#57534b` / `#7a766c` |
| Main buttons, links (Co-helper) | `--mor-700` | `#3f3b34`, white text |
| Co-helper's speech, banners, strips | `--co-tint` / `--co-tint-strong` / `--co-ink` | `#f3f1ec` / `#e9e6df` / `#33302a` |
| The mic, the yes button (the parent) | `--genda-500` | `#ffd23f`, text `#2e2600` |
| The parent's speech | `--genda-100` | `#fff7d6` |
| Accent as text | `--genda-text` | `#8a6500` |
| Stop and real risk only | `--sindoor-600` / `-700` / `-100` | `#d92d20` / `#b42318` / `#fee4e2` |
| Done, verified | `--tulsi-600` / `-700` / `-100` | `#3f8a44` / `#2f6b33` / `#e6f3e3` |
| The parent's phone at night | `--chuna` and friends | warm charcoal from `#151514`, never black or blue |

The full token set is in `ui-samples/tokens.css` (base) and `ui-samples/palettes.css` (the `makhan` block and the light-tone rules).

## Rules the designs follow

- **Light, never heavy.** Co-helper speaks in a soft tint with dark text, not in dark blocks. No blue and no purple anywhere.
- **One memorable thing:** the mic is a butter-yellow disc ringed by the word "speak" in ten scripts. The chosen language sits on top, and while the parent talks the ring becomes a level meter.
- **Colour has one job each:** yellow is the parent (mic, yes, their words), charcoal is Co-helper, red is only stop or risk, green is only done.
- **Type:** Anek (Ek Type, OFL), one family for Latin and nine Indian scripts. Headings use the condensed width.
- **Elder sizes on the parent's phone:** text at least 24sp (20sp for secondary details), every button at least 64dp tall with a text label.
- **Copy:** Hindi follows `core/i18n/PhraseTable.kt`, with no gendered first-person verbs. English lines use the parent's name, never "she" or "he". Bangla, Tamil and the other scripts are drafts for a native speaker.

## Known gaps

- The family-feed contract has no field for what the parent actually said, so the quoted parent lines in the family views are sample text. Showing them for real needs that field.
- The QR codes are drawings that encode nothing.
- The ride and grocery apps under the overlay are generic drawings, not real apps.
