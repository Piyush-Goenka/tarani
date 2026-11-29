---
id: CH-40
title: Family dashboard
status: done
priority: P0
lane: dashboard
suggested_owner: teammate-b
owner: agent:claude-ch-40
estimate: M
depends_on: [CH-01]
owns_paths: [dashboard/]
---

# CH-40: Family dashboard

**Goal:** A static web page the adult child opens from a Co-helper notification, the family view in the app, or the setup QR code. It shows a live timeline of what Co-helper did for their parent, today's reminders, the alerts, when the phone was last seen, and a "Log intact" badge that proves nothing was edited. It works with no backend at all in demo mode (`?key=demo`).

**Read first:** plan › Global Constraints (Family layer), Contracts v1 › `/family-feed` and the hash chain; spec › the "Family audit log" row, and Supabase's free plan pausing after 7 idle days.

**Files**
- Create under `dashboard/`: `package.json`, `vite.config.ts`, `tsconfig.json`, `index.html`, `.env.example` (`VITE_BACKEND_BASE_URL=`)
- Create in `dashboard/src/`: `main.tsx`, `App.tsx`, `api.ts`, `chain.ts`, `group.ts`, `merge.ts`, `risk.ts`, `styles.css`
- Create in `dashboard/src/components/`: `Timeline.tsx`, `TaskCard.tsx`, `ChainBadge.tsx`, `RemindersToday.tsx`, `AlertsPanel.tsx`, `LastSeen.tsx`
- Test: `dashboard/src/*.test.ts` (Vitest)

**Interfaces**
- Consumes: `contracts/ts/hash.ts` (`verifyChain`) and `contracts/ts/types.ts`, imported through the Vite alias `@contracts` pointing at `../contracts/ts`, with `server.fs.allow: [".."]`. Also consumes `contracts/fixtures/family-feed.response.demo.json` for demo mode.
- Produces:
```ts
export async function fetchFeed(base: string, key: string, afterSeq: number): Promise<FamilyFeedResponse>   // key "demo" -> the fixture
export async function chainStatus(familyId: string, events: ActionRow[]): Promise<{ ok: boolean; brokenAtSeq: number | null }>
export function groupByTask(events: ActionRow[]): TaskGroup[]       // newest first; events without task_id stand alone
export function mergeEvents(current: ActionRow[], incoming: ActionRow[]): ActionRow[]   // dedupe by seq, ascending
export function remindersToday(events: ActionRow[], now: Date): { taken: number; missed: number; pending: number }
export function riskLabel(r: Risk): string                         // "High" | "Low" | ""
export type TaskGroup = { taskId: string | null; events: ActionRow[]; title: string; risk: Risk; lastTs: string }
```
- The page:
  - The header shows "<parent_name>'s Co-helper", `LastSeen` ("Phone last seen 2 min ago"), and `ChainBadge` ("Log intact" in green, or "Log changed at #n" in red, always with text and not colour alone).
  - `AlertsPanel` lists high-risk events, newest first.
  - `RemindersToday` shows the counts.
  - `Timeline` shows `TaskCard`s. Each card lists its steps with time, `summary_en`, and `summary_parent` in a smaller font. Rehearsal tasks are badged.
- It polls `fetchFeed` every 2000 ms with `after_seq` set to the last seq, then merges the result.
- The URL is `/?key=<view_key>`. A missing key shows the message "Open this page from the Co-helper app".

**Steps**
- [x] 1. Scaffold with `npm create vite@latest dashboard -- --template react-ts`, then add `vitest`, with scripts `"test": "vitest run"` and `"build": "vite build"`. Configure the `@contracts` alias.
- [x] 2. Write the failing tests:
```ts
test("groups events by task, newest first", () => expect(groupByTask(demo.events).map((g) => g.taskId).slice(0, 2)).toEqual(["t2", "t1"]));
test("chain badge is ok for the demo fixture", async () => expect((await chainStatus(demo.family.id, demo.events)).ok).toBe(true));
test("chain badge finds a tampered event", async () =>
  expect((await chainStatus(demo.family.id, tamper(demo.events, 2))).brokenAtSeq).toBe(2));
test("remindersToday counts taken and missed", () => expect(remindersToday(demo.events, demoNow)).toEqual({ taken: 1, missed: 1, pending: 0 }));
test("mergeEvents dedupes by seq", () => expect(mergeEvents(demo.events.slice(0, 3), demo.events.slice(2)).length).toBe(demo.events.length));
```
  Adjust the expected task ids and counts to the actual `family-feed.response.demo` fixture from CH-01, and note them in the Log. Never change the fixture to suit the test.
- [x] 3. Run `cd dashboard && npm test`. Expected: FAIL. Implement the modules, then run again. Expected: PASS.
- [x] 4. Build the components and `App`. Check `npm run dev` with `?key=demo`: the timeline, the badge, the reminders and the alerts all render, and the layout works on a phone-width screen.
- [ ] 5. Deploy (P1 step, with the human):
  1. Run `npm run build`, and host `dist/` on Netlify, Vercel or GitHub Pages (the human picks and owns the account).
  2. Set `VITE_BACKEND_BASE_URL` to `<SUPABASE_URL>/functions/v1`.
  3. Set the Supabase secret `DASHBOARD_BASE_URL` to the deployed URL.
- [x] 6. Ask the human to approve the commit `feat(dashboard): family dashboard with chain badge`.

**Done when**
- `npm test` passes.
- Demo mode renders.
- After deployment, a real pairing's `dashboard_url` shows live events within 2 s of logging.

## Log
- 2026-11-28 04:43 claimed by agent:claude-ch-40 (forced)
- 2026-11-28 04:43 force-start approved by the human on 2026-11-28 to run in parallel with CH-01; works in the main checkout inside its own owns_paths (no worktree until the first commit exists); contract-dependent tests run once CH-01's files land
- 2026-11-28 05:15 agent done: npm test 52/52 (vitest node environment), tsc -b and oxlint clean, npm run build OK (244 KB JS, 77 KB gzip). Versions: react 19.3.1, vite 8.3.8, vitest 5.1.0, typescript 6.0.3 (resolved --before=2026-11-14). Fixture expectations held exactly: groupByTask starts [t2, t1], remindersToday {taken 1, missed 1, pending 0}, tamper seq 2 gives brokenAtSeq 2, mergeEvents gives 13, DEMO_NOW = last_seen + 2 min
- 2026-11-28 05:15 design: India time everywhere; chainStatus also requires seq 1 and no gaps; no Web Crypto shows 'Log not checked', never a false 'Log intact'; ?key=demo&tamper=<seq> demos the red badge in the viewer's browser only; a 'Sample data' strip in demo mode; base ./ for any host path; no-referrer and noindex meta. Lead checked the 390 px screenshot: header, badge, alerts, reminders and task cards render correctly
- 2026-11-28 05:15 status -> in_review: steps 1 to 4 done and verified (52/52 tests, build OK, phone-width screenshots in the lead's scratchpad); step 5 (deploy) is the human's and now optional, since the family app shows the log in-app; waiting for commit approval
- 2026-11-28 05:18 status -> done: committed 34791f5 on main (52/52 tests, build OK, lead re-ran both). Step 5 (hosting) is optional now that the family app shows the log in-app; the live 2 s check moves to integration (CH-52)
