---
id: CH-35
title: Family push: join, tokens and FCM alerts
status: done
priority: P0
lane: backend
suggested_owner: teammate-b
owner: agent:claude-s2-ch-35
estimate: M
depends_on: [CH-34]
owns_paths: [supabase/functions/family-join/, supabase/functions/family-token/, supabase/functions/_shared/fcm.ts, supabase/functions/_shared/alerter_push.ts, supabase/functions/_shared/alerter.ts, supabase/functions/_shared/tests/push_test.ts]
---

# CH-35: Family push: join, tokens and FCM alerts

**Goal:** Family members join with the 6-character pair code from the parent's setup screen. From then on, every high-risk event reaches each joined family phone within seconds as a push notification, through Firebase Cloud Messaging (FCM).

**Read first:** plan › Global Constraints (Family layer), Decisions 8 and 9, Contracts v1 › `/family-join` and `/family-token`, Backend shapes (`PushSender`, `PushMessage`, `Alerter`, `Repo`), Database (`members`).

**Files**
- Create: `supabase/functions/_shared/fcm.ts` (`FcmSender`), `supabase/functions/_shared/alerter_push.ts` (`PushAlerter`, `formatAlert`)
- Modify (replace the CH-03 stub): `supabase/functions/_shared/alerter.ts`. `alerterFromEnv` returns a `PushAlerter` when `FCM_PROJECT_ID` and `FCM_SERVICE_ACCOUNT_JSON` are set, and the `NoopAlerter` otherwise.
- Create: `supabase/functions/family-join/{index,handler}.ts`, `supabase/functions/family-token/{index,handler}.ts`
- Test: `supabase/functions/_shared/tests/push_test.ts`, `supabase/functions/family-join/family_join_test.ts`, `supabase/functions/family-token/family_token_test.ts`

The `jose` import is already declared in `deno.json` by CH-03.

**Interfaces**
- Consumes (CH-03):
  - From `Repo`: `familyByPairCode`, `createMember`, `memberByTokenHash`, `updateMemberFcmToken`, `membersOf`.
  - `Family`, `ActionRow`, `Deps`, `readJson`, `requireAppKey`, `json`, `errorResponse`, `newToken`, `sha256Hex`.
  - `PushSender` and `PushMessage` (plan › Backend shapes).
- Produces:
```ts
export class FcmSender implements PushSender {
  constructor(projectId: string, serviceAccountJson: string, fetchFn?: typeof fetch, now?: () => Date)
}
export function formatAlert(family: Family, row: ActionRow, dashboardBase: string): PushMessage
export class PushAlerter implements Alerter { constructor(repo: Repo, sender: PushSender, dashboardBase: string) }
export async function handle(req: Request, deps: Deps): Promise<Response>   // in family-join/handler.ts and family-token/handler.ts
```
- **`FcmSender`:**
  - **Access token:**
    1. Sign a JWT (RS256) with the service account's `private_key`, using `jose` (`importPKCS8`, `SignJWT`). Claims: `iss` and `sub` set to the account's `client_email`, `aud` = `https://oauth2.googleapis.com/token`, `scope` = `https://www.googleapis.com/auth/firebase.messaging`, `iat` = now, `exp` = now + 3600.
    2. Exchange it at `POST https://oauth2.googleapis.com/token`, with the form fields `grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer` and `assertion=<jwt>`.
    3. Cache the access token until 5 minutes before it expires.
  - **Sending:** `POST https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`, with `Authorization: Bearer <token>` and this body:
    `{ message: { token, notification: { title, body }, data, android: { priority: "HIGH", notification: { channel_id: msg.channel } } } }`.
    Every `data` value must be a string.
  - **Results:**
    - 200 returns `"ok"`.
    - 404, or a 400 whose error status is `UNREGISTERED` or an `INVALID_ARGUMENT` about the token, returns `"unregistered"`.
    - Anything else returns `"error"`. It is logged and never thrown.
- **`formatAlert`** builds:
  - Title: `Co-helper: <parent_name>`.
  - Body: `<summary_en>`, plus `"<summary_parent>"` on a new line when present, at most 300 characters in all.
  - Channel `"alerts"`.
  - Data: `{ kind, seq: String(seq), family_id, dashboard_url: <dashboardBase>/?key=<view_key> }`.
- **`PushAlerter.alert`** sends to every member of `membersOf(family.id)` that has a non-null `fcm_token`:
  - An `"unregistered"` result clears that member's token, with `updateMemberFcmToken(id, null)`.
  - It returns true when at least one send is `"ok"`.
  - With no members it returns false, and the dashboard still shows the event.
- **The `family-join` handler:**
  1. `requireAppKey`, then `readJson(req, "family-join", "request")`.
  2. Normalize the code: uppercase it, and drop spaces and dashes.
  3. `familyByPairCode`. An unknown code is a 404 `not_found`.
  4. `member_token = newToken(32)`, then `createMember({ family_id, display_name, member_token_hash: sha256Hex(member_token), fcm_token })`.
  5. Return 200 `{ member_id, member_token, family: { id, parent_name, home_language }, dashboard_url }`.
- **The `family-token` handler:**
  1. Read the `x-member-token` header and look it up with `memberByTokenHash(sha256Hex(token))`. No match is a 401.
  2. `readJson(req, "family-token", "request")`, then `updateMemberFcmToken(id, fcm_token)`.
  3. Return 200 `{ ok: true }`.

**Steps**
- [x] 1. Write the failing tests. They use `MemoryRepo`, a fake `PushSender` that records messages, and a mocked `fetchFn` for `FcmSender`:
```ts
Deno.test("join links a member with a valid code", async () => {
  const r = await joinCall({ pair_code: "abc-234", display_name: "Rohan", fcm_token: "f1" }, appKey);
  assertEquals((await repo.membersOf(fam)).map((m) => m.fcm_token), ["f1"]); assertEquals(r.family.parent_name, "Asha"); });
Deno.test("join with an unknown code is 404", ...);
Deno.test("join requires the app key", ...);                 // 401
Deno.test("token update needs a member token", ...);         // 401 without x-member-token
Deno.test("token update stores the new token", ...);
Deno.test("formatAlert builds the alert message", () => {
  const m = formatAlert(family, row({ summary_en: "Missed medicine: BP ki dawai", summary_parent: "दवाई नहीं ली" }), "https://dash.example.com");
  assertEquals(m.title, "Co-helper: Asha"); assertEquals(m.channel, "alerts"); assertStringIncludes(m.data.dashboard_url, "https://dash.example.com/?key="); });
Deno.test("the alerter sends to every member with a token", ...);
Deno.test("an unregistered token is cleared", ...);
Deno.test("the alerter returns false with no members", ...);
Deno.test("fcm sender exchanges the JWT once and reuses the token", ...);   // two sends -> one call to oauth2.googleapis.com
Deno.test("fcm sender maps 404 to unregistered", ...);
Deno.test("alerterFromEnv is a no-op without FCM settings", ...);
```
  For the JWT test, generate a throwaway RSA key inside the test (`crypto.subtle.generateKey`, exported as PKCS8). Never commit a real key.
- [x] 2. Run `cd supabase/functions && deno task test`. Expected: FAIL. Implement the files, then run again. Expected: PASS.
- [ ] 3. With the human, set up the service account:
  1. In the Firebase project from CH-26, create a service-account key: Project settings > Service accounts > Generate new private key.
  2. Set `FCM_PROJECT_ID` and `FCM_SERVICE_ACCOUNT_JSON` as Supabase secrets, with the JSON as one string.
  3. Never save the key file inside the repo, and delete the downloaded file once the secret is set.
- [ ] 4. Deploy with `supabase functions deploy family-join family-token log-action`. Redeploying log-action makes it pick up the push alerter.
- [ ] 5. Live check. It needs a phone running CH-26; if none is ready yet, note in the Log that the check moves to CH-52.
  1. Join from the family phone.
  2. Log a high-risk event with curl. Expected: the notification arrives within 10 s, even with the app closed.

  Record the result in the Log, without any tokens.
- [ ] 6. Ask the human to approve the commit `feat(backend): family join and push alerts`.

**Done when**
- The tests pass.
- A real push notification has arrived on a joined phone from a logged high-risk event, or the Log says the check moved to CH-52.

## Log
- 2026-11-28 05:05 from CH-01: FamilyJoinRequest.pair_code accepts lower case, spaces and dashes (normalize after readJson); PairResponse.join_link is exactly cohelper://join?code=<pair_code>
- 2026-11-28 05:15 from CH-03: alerterFromEnv takes (repo, env?) so the push alerter can read members; deps.ts builds dependencies lazily once per isolate, so CH-35 only replaces the body of alerterFromEnv in alerter.ts
- 2026-11-28 05:22 claimed by agent:claude-s2-ch-35 (forced)
- 2026-11-28 05:22 force-start approved by the human 2026-11-28 to run in parallel with CH-34 (in progress); unit tests need only the committed CH-03 code; works in worktree .worktrees/ch-35-family-push on branch ch-35-family-push
- 2026-11-28 05:29 started in .worktrees/ch-35-family-push: baseline deno task test 69 passed, 0 failed; commit process per coordinator: the agent stages its files, the coordinator commits
- 2026-11-28 05:42 steps 1-2: red run 71 passed, 44 failed (stubs); green run deno task test 115 passed, 0 failed (69 CH-03 + push_test 29 + family_join_test 11 + family_token_test 6); deno check of both index.ts and deno lint clean; 10 mutation checks each caught by its test. Exported names match the card; no differences found
- 2026-11-28 05:42 additions beyond the card: alerter_push.ts also exports dashboardUrl(base, viewKey) (used by formatAlert and family-join; drops trailing slashes, relative /?key= when DASHBOARD_BASE_URL is unset) and ALERT_BODY_MAX_CHARS; PushAlerter pushes once per distinct token (a phone that joined twice) and re-reads members before clearing, so a token rotated during the push is kept; family-join trims display_name and answers 400 for a blank one
- 2026-11-28 05:42 FcmSender extras: 8 s timeout per Google call; a 401 drops the cached access token; concurrent sends share one token exchange; kid header from private_key_id; escaped newlines in private_key tolerated; a bad FCM_SERVICE_ACCOUNT_JSON is logged (never quoted) and returns error. alerter.ts: only the alerterFromEnv body, its two stub comments and the unused param names (_repo, _env) changed; exports and types unchanged, deps.ts untouched
- 2026-11-28 05:42 steps 3-5 wait for the human: Firebase service-account key (project from CH-26), secrets FCM_PROJECT_ID, FCM_SERVICE_ACCOUNT_JSON and DASHBOARD_BASE_URL, deploy family-join family-token log-action (log-action needs CH-34 merged first), then the live push; with no CH-26 phone ready the live check moves to CH-52. Step 6: the coordinator commits
- 2026-11-28 05:42 status -> in_review: branch ch-35-family-push, 10 files staged, not committed (coordinator commits); base commit ae1122b; deno task test 115 passed, 0 failed (46 new: push 29, family-join 11, family-token 6); deno check and lint clean; service account, deploy and live push wait for the human
- 2026-11-28 05:44 status -> done: merged into main: commit e5fb433, merge efe6107; main backend 284/284. Service account, deploy and the live push move to CH-38 step 4 (the live push itself to CH-52 if no family phone runs CH-26 yet)
