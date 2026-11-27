# Contracts v1

The frozen interface between the lanes of the Co-helper build: the Android app (Kotlin), the Supabase Edge Functions (Deno) and the family dashboard (Vite). Every lane builds and tests against these files, so each one can move in parallel without waiting for the others.

The source of truth for the shapes is the "Contracts v1" section of [`docs/plans/2026-11-28-co-helper-build-plan.md`](../docs/plans/2026-11-28-co-helper-build-plan.md). This folder turns it into machine-checkable files.

## The freeze rule

Nothing in this folder changes without the human's approval. If a card needs a different shape, the card goes to `blocked` with the reason in its Log, the human decides, and the CH-01 owner applies the change here and in both copies (the Kotlin mirror in CH-02 and the Supabase copy in CH-03) at once. Never patch a fixture to make a test pass.

## What is here

| Path | What it is |
|---|---|
| `allowlist.json` | The apps and URL prefixes the agent may operate. Nothing outside it is ever opened or tapped. CH-50 applies corrections from the device spike (CH-04). |
| `schemas/<name>.schema.json` | JSON Schema (draft 2020-12), one file per endpoint or shared shape, with one `$defs` entry per kind: `request`, `response` or `action`. |
| `fixtures/<schema>.<kind>.<case>.json` | Golden examples. Every fixture validates against `schemas/<schema>.schema.json#/$defs/<kind>`. |
| `fixtures/hash-vectors.json` | Three chained rows whose canonical strings and hashes were computed outside TypeScript (Python and `shasum`). They pin the hash chain for every implementation. |
| `fixtures/family-feed.response.demo.json` | A 13-event demo day for "Asha" (reminders, a grocery rehearsal, a Cash auto ride), chained with `ts/hash.ts`. The dashboard's demo mode (`?key=demo`) shows it. |
| `fixtures/screens/synthetic/*.xml` | Hand-written `uiautomator dump` screens (1080x2400) for Uber, Blinkit, Zepto, PhonePe and Maps. Android tests assert on their exact texts. |
| `fixtures/screens/real/*.xml` | Scrubbed dumps from the team's phone (CH-04). Tests load `real/<name>.xml` first and fall back to `synthetic/<name>.xml`. |
| `ts/types.ts` | The contract types in TypeScript. No imports, so Deno, Vite and the browser can all use it. |
| `ts/hash.ts` | The hash chain: `GENESIS_HASH`, `stableStringify`, `canonicalRow`, `chainHash`, `verifyChain`. No imports; uses Web Crypto. |
| `ts/*_test.ts` | The checks below. |

Schemas: `common`, `screen-snapshot`, `agent-action`, `stt`, `tts`, `understand`, `agent-step`, `log-event`, `pair`, `family-feed`, `family-join`, `family-token`, `daily-digest` and `error`.

Where each kind lives:

| Schema | `$defs` kinds | Helper `$defs` |
|---|---|---|
| `stt`, `tts`, `understand`, `agent-step`, `pair`, `family-join`, `family-token`, `daily-digest` | `request`, `response` | `understand`: `UnderstandContext` and the slot shapes (`RideSlots`, `GrocerySlots`, `GroceryItem`, `RouteSlots`, `FormSlots`, `ScamSlots`, `ReminderAckSlots`, `EmptySlots`); `agent-step`: `StepHistoryItem` |
| `log-event` | `request` (LogEvent), `response` (LogActionResponse) | `LogEventFields` |
| `family-feed` | `response` | `ActionRow` (LogEventFields plus seq, server_ts, prev_hash and hash, closed with `unevaluatedProperties: false`) |
| `error` | `response` (ErrorBody) | |
| `agent-action` | `action` (a `oneOf` over the 12 variants, each named by its `type`) | |
| `screen-snapshot` | `snapshot`, `node` | |
| `common` | | `Lang`, `Category`, `Intent`, `EventKind`, `Risk`, `SpeechProvider`, `SavedPlace`, `FamilyInfo`, `Uuid`, `Timestamp`, `Hash` |

Choices the plan left open, now fixed by the schemas:
- `event_id` is a UUID. Other ids are free-form strings (the demo feed uses task ids like `t1`).
- Every timestamp is `date-time` with an offset and seconds. In Kotlin, format with `DateTimeFormatter.ISO_OFFSET_DATE_TIME`, because `OffsetDateTime.toString()` drops `:00` seconds.
- `PairResponse.join_link` is exactly `cohelper://join?code=<pair_code>`. `FamilyJoinRequest.pair_code` also accepts lower case, spaces and dashes (CH-35 normalizes the code after validation); `PairResponse.pair_code` is strict.
- Slot shapes require their keys but allow extra ones. A clarifying reply may keep its intent with incomplete slots (`destination_query: ""`, `items: []`). Intents with empty slots require exactly `{}`.
- `maxLength` counts code points, so each Devanagari vowel sign counts as one character. Limits: `summary_en` 200, `narration` 80, `thought` 200, TTS text 1 to 600.
- `types.ts` also exports the enum arrays (`LANGS`, `EVENT_KINDS` and so on) and a `LIMITS` object, and its tests fail if they drift from the schemas.

## Validating against a schema

Every schema has an absolute `$id` of the form `https://cohelper.example/schemas/<name>.schema.json` (`.example` is a reserved domain, so it never resolves to a real site), and cross-file references are relative, such as `common.schema.json#/$defs/Lang`. Load all schemas into one Ajv instance, then look a validator up by `$id` and kind:

```ts
import { Ajv2020 } from "ajv";
// ajv-formats is CommonJS: at runtime the default import is the plugin function, but Deno types it
// as the module namespace, so cast it once here.
import addFormatsImport, { type FormatsPlugin } from "ajv-formats";
const addFormats = addFormatsImport as unknown as FormatsPlugin;

const ajv = new Ajv2020({ strict: true, allErrors: true });
addFormats(ajv);
for (const schema of allSchemas) ajv.addSchema(schema);
const validate = ajv.getSchema("https://cohelper.example/schemas/stt.schema.json#/$defs/request");
```

The plain default import `import Ajv2020 from "npm:ajv@8/dist/2020.js"` fails type-checking on Deno 2.9, so use the form above (CH-03 uses it too).

## Rules every fixture follows

- Every property is present, and nullable ones are written as `null`. The Kotlin side encodes with `explicitNulls`, so a missing key would break its round-trip test.
- Numbers that are `Double` in Kotlin (`confidence`, `lat`, `lng`, `speed`) always have a non-zero fractional part, such as `0.91` or `28.6315`. Integers (`seq`, ids, bounds, `amount_inr`, `ms`) never have a decimal point.
- Placeholders only: the parent "Asha", the place "Hanuman Mandir, CP", the number 9999999999, and `example` hosts. No real names, phone numbers, emails or addresses.
- No em dash character anywhere.

## The hash chain

`log-action` (CH-34) chains every stored event, and the dashboard (CH-40) re-checks the chain in the browser with the same `ts/hash.ts`:

```
GENESIS_HASH         = "0" repeated 64 times
canonicalRow(row)    = JSON.stringify([family_id, seq, event_id, task_id ?? "", kind, risk, summary_en,
                                       summary_parent ?? "", parent_language,
                                       stableStringify(payload), client_ts, server_ts])
chainHash(prev, row) = lowercase hex SHA-256 of the UTF-8 bytes of prev + "|" + canonicalRow(row)
```

Every stored field except `family_id` (which the row is filed under) is covered, so moving an event to another task or changing its phone time also breaks the chain.

`verifyChain` checks each row's hash and its link to the previous row, requires `GENESIS_HASH` for seq 1, and accepts a page that starts mid-chain (the dashboard verifies rows after `after_seq`). Feed rows carry no `family_id`, so add `family.id` to each row before verifying.

## Synthetic screens

The dumps use the exact `uiautomator dump` attribute set and order. They are indented, one node per line, while `adb shell uiautomator dump` writes a single line, so a parser must walk element children only. `ts/screens_test.ts` simulates the rules of the cards that read these screens (the CH-10 serializer, CH-11 node matching, CH-16 amount, cash and payment-screen detection, and the CH-18 to CH-20 selectors), so a change that breaks a downstream test fails here first.

## Where the copies live

- **Android (CH-02)** mirrors every type as `@Serializable` Kotlin in `android/app/src/main/java/com/cohelper/core/model/`, and its `ContractRoundTripTest` decodes and re-encodes every fixture here.
- **Supabase (CH-03)** copies `ts/*.ts` (except the `*_test.ts` files), `schemas/*.json` and `allowlist.json` into `supabase/functions/_shared/contracts/` with `supabase/sync-contracts.sh`. A test there fails when the copy drifts.
- **Dashboard (CH-40)** imports `ts/` through the Vite alias `@contracts`.

## Running the checks

```bash
cd contracts && deno test --allow-read
```

Deno 2.9.8 is enough. On the lead's machine it lives in the project at `.tools/bin/deno` (ignored by git), so there `PATH="$PWD/../.tools/bin:$PATH" deno test --allow-read` works without a global install.
