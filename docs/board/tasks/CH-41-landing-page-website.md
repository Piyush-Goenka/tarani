---
id: CH-41
title: Landing page website
status: in_review
priority: P0
lane: website
suggested_owner: teammate-b
owner: agent:codex
estimate: L
depends_on: []
owns_paths: [website/]
---

# CH-41: Landing page website

**Goal:** A polished, fast, one-page website that shows judges, families and partners what Co-helper is and does. It covers:
- the problem, how it works, and every feature;
- the three demo flows, animated inside phone mockups;
- the safety rules and the family view;
- how it compares with general assistants.

The design should feel warm, trustworthy and Indian rather than generic. It is a static site in `website/`, separate from the family dashboard (CH-40).

**Read first:**
- Plan: Global Constraints, Decisions (especially 8, 9 and 11), Architecture.
- Spec, `docs/research/Elderly voice agent landscape and tools.md`:
  - the summary at the top;
  - "The product is a consent-first co-helper...";
  - the demo-flow table;
  - "Nobody ships own-language voice...";
  - the judge answer table and the three claims that backfire;
  - the India numbers.
- **Before designing anything, load the `frontend-design:frontend-design` skill with the Skill tool and follow it.** If the `design-consultation` or `design-shotgun` skills are available, you may use one to explore 2 or 3 directions first. Pick one and say why in the Log.

**Files**
- Create in `website/`:
  - `package.json`, `vite.config.ts`, `tsconfig.json`
  - `index.html`: title, meta description, Open Graph tags, favicon
  - `public/og-image.png` (1200x630), `public/favicon.svg`
- Create in `website/src/`:
  - `main.tsx`, `App.tsx`
  - `content.ts`: every piece of copy, every number and its source, in one file
  - `styles/`: tokens, base, sections
  - `components/`: one file per section, plus `PhoneMockup.tsx` and `FlowPlayer.tsx`
- Test: `website/src/content.test.ts`, `website/src/a11y.test.tsx` (Vitest)

**Page structure** (top to bottom; all copy lives in `content.ts`)
1. **Hero:**
   - The name "Co-helper". It is a placeholder, so the team can rename it by editing `content.ts`.
   - The tagline "Bolo, ho jayega.", with its meaning "Just say it. It gets done.", and a one-line subhead.
   - A phone mockup playing flow 1.
   - Two buttons: "Watch the 2-minute demo" (hidden until `links.demoVideoUrl` is set) and "See how it works", which scrolls down.
2. **The problem:** four numbers, each linking to its source.
   - 149 million Indians aged 60+ in 2022, 347 million by 2050 (India Ageing Report 2023).
   - 66% of elders find digital tools "too confusing" (HelpAge India 2025).
   - ₹4,005 crore lost by seniors to cyber fraud in 2025, across 1,03,488 complaints (Rajya Sabha reply).
   - A full-time helper costs ₹25,000 to ₹30,000 a month (the figures in the report).
3. **How it works**, in three steps:
   1. Speak in your own language.
   2. It reads the request back and asks "haan?" twice before anything final.
   3. It does the task in your own apps while you watch, then tells your family.
4. **Features:** a grid of 8 cards, each with an icon, a title and two lines of text.
   - It replies in your language.
   - It does the task in your own apps: rides, groceries, routes, forms.
   - It never touches money: Cash and Cash on Delivery only, no UPI, OTP or PIN screens, and a spending cap.
   - It asks twice, and stops when you say "ruko".
   - Medicine reminders repeat, then alert the family.
   - A scam check, with a one-tap call to 1930.
   - Family mode, with push alerts and a daily summary.
   - A log the parent and the child both see, which shows if anything was edited.
5. **See it work:** `FlowPlayer` plays the three demo flows inside `PhoneMockup` as step-by-step animations.
   - Each flow shows the speech bubble, the read-back, the two "haan" answers, the step banner over a simplified app screen, and the result.
   - Tabs: "Ride (Hindi)", "Groceries (Bengali)", "Missed medicine".
   - On the ride flow, a language switch replays the same request in Hindi, Tamil, Bengali and English, and the replies follow the language.
6. **For families:** a second phone mockup with a family-mode push notification ("Co-helper: Asha. Missed medicine: BP ki dawai") and the family view timeline.
7. **Safety first:**
   - The rules are enforced in code, not by the AI: allowlisted apps only, no payment screens, double confirmation, rehearsal mode, and a stop word.
   - Privacy: the parent sees the same log the family sees, and setup asks what to share.
8. **Built for a different person:** a short comparison with general assistants, dated November 2026 and with sources.
   - Use only the facts in the report's judge table, phrased the way the report recommends ("built for a fluent English-speaking owner on a new phone").
   - Never say "nobody else operates apps", "nobody else speaks Indian languages" or "cheaper than ChatGPT".
   - No competitor logos.
9. **Built with:** Wispr Flow (the app was built by voice), Claude Sonnet 5.5, ElevenLabs, Supabase and Firebase, plus a line for the India Runs on Voice hackathon. Text only: no third-party logos.
10. **Roadmap:** a WhatsApp front end, Play-compliant routines and AppFunctions, more languages, doctor booking, and pension life certificate guidance.
11. **Footer:**
    - A team placeholder (the team fills in names later) and a contact placeholder, `team@example.com`.
    - The list of sources, and a note that this is a hackathon prototype.

**Design rules**
- **Feel:** warm, trustworthy, Indian and calm, not a generic SaaS template.
  - The `frontend-design` skill decides the details: a distinctive pair of typefaces, a palette with real contrast, purposeful motion.
  - Record the choices (fonts, colours, spacing scale) in `styles/tokens.css` and in the Log.
- **Indic scripts:**
  - Load Noto Sans Devanagari, Bengali and Tamil (or equivalents) for those strings, and mark them with `lang="hi"`, `lang="bn"` and `lang="ta"`.
  - Translations other than Hindi are drafts: list them in the Log as "needs native review".
- **Accessibility:**
  - Large type: body text at least 18px on mobile.
  - WCAG AA contrast, visible focus states, and every control reachable by keyboard.
  - With `prefers-reduced-motion`, the flow animations become static step lists.
- **Mobile first:** it must look right at 360px wide, then on tablet and desktop.
- **Honest:**
  - No fake testimonials, and no invented user counts or ratings.
  - No download link for the APK: Play Protect blocks sideloaded accessibility apps in India, and judges should not sideload.
  - Every number has a source.
- **Fast:**
  - A static build with no tracking scripts, and compressed images.
  - Lighthouse mobile scores of 90 or more for Performance, Accessibility, Best Practices and SEO.
- **Copy:** no em dashes, and placeholders only for people and contact details.

**Interfaces**
- Consumes: nothing from other cards. Later, it can use CH-62's video link and CH-58's screenshots (optional step 8).
- Produces: `website/dist/` (static), and `content.ts`, which exports:
```ts
export const site: { name: string; tagline: string; taglineMeaning: string; subhead: string };
export const stats: { value: string; label: string; source: { title: string; url: string; year: number } }[];
export const features: { icon: string; title: string; body: string }[];
export const flows: { id: string; kind: "ride" | "grocery" | "reminder"; title: string; lang: string;
  steps: { speaker: "parent" | "cohelper" | "app" | "family"; text: string; lang: string; confirm?: boolean }[] }[];
export const comparison: { assistant: string; builtFor: string; source: { title: string; url: string } }[];
export const roadmap: string[];
export const links: { demoVideoUrl: string | null; dashboardDemoUrl: string | null };
```

**Steps**
- [x] 1. Load the `frontend-design` skill and read the spec sections above. Before writing any code, put a short design direction in the Log: 3 to 5 lines covering mood, type, colour and motion.
- [x] 2. Scaffold with `npm create vite@latest website -- --template react-ts`. Add these dev dependencies inside `website/` only: `vitest`, `jsdom`, `@testing-library/react`, `axe-core`, `lighthouse`. Add the scripts `"test": "vitest run"` and `"build": "vite build"`.
- [x] 3. Write the failing tests:
```ts
test("every stat has an https source and a year", () => stats.forEach((s) => {
  expect(s.source.url).toMatch(/^https:\/\//); expect(s.source.year).toBeGreaterThan(2015); }));
test("copy has no em dash", () => expect(JSON.stringify(allContent)).not.toContain("\u2014"));
test("no APK download link anywhere", () => expect(JSON.stringify(allContent).toLowerCase()).not.toMatch(/\.apk|download the app/));
test("no banned claims", () => ["nobody else operates apps", "nobody else speaks", "cheaper than chatgpt"]
  .forEach((p) => expect(JSON.stringify(allContent).toLowerCase()).not.toContain(p)));
test("ride and grocery flows ask twice before the final step", () => flows.filter((f) => f.kind !== "reminder")
  .forEach((f) => expect(f.steps.filter((s) => s.speaker === "parent" && s.confirm).length).toBe(2)));
test("the reminder flow ends with a family notification", () =>
  expect(flows.find((f) => f.kind === "reminder")!.steps.at(-1)!.speaker).toBe("family"));
test("the rendered page has no axe violations", async () => {
  render(<App />); expect((await axe.run(document.body)).violations).toEqual([]); });
```
- [ ] 4. Run `cd website && npm test`. Expected: FAIL. Implement `content.ts`, the sections and the components, then run again. Expected: PASS.
- [ ] 5. Check it by eye:
  1. Run `npm run build && npx vite preview`.
  2. Take screenshots at 360, 768 and 1440px wide with a one-shot headless Chrome (`--headless=new --screenshot=...`). Never kill Chrome by name.
  3. Compare them with the design direction, and fix whatever looks off.
- [ ] 6. Run Lighthouse on the preview URL with `npx lighthouse <url>` from inside `website/` (mobile is its default). Record the four scores in the Log, and fix anything below 90.
- [ ] 7. Deploy, with the human: host `website/dist/` on Netlify, Vercel or GitHub Pages (the human picks and owns the account), and record the URL in the Log.
- [ ] 8. Optional, later: once CH-62's video and CH-58's screenshots exist, set `links.demoVideoUrl` and add the real screenshots beside the mockups.
- [ ] 9. Ask the human to approve the commit `feat(website): landing page`.

**Done when**
- `npm test` and `npm run build` pass.
- The page looks right at 360, 768 and 1440px wide.
- Lighthouse mobile scores are 90 or more in all four categories.
- It is deployed, or the Log says deployment is waiting for the human.

## Log
- 2026-11-28 05:09 claimed by agent:claude-ch-41
- 2026-11-28 05:09 works in the main checkout inside website/ only (no commit exists yet, so no worktree); disjoint from every in-progress card
- 2026-11-28 05:34 design direction: 'Spoken in many scripts, one voice'. Type: Anek by Ek Type ('anek' means many), one family across Latin, Devanagari, Bangla and Tamil; width axis 75% for the display and big numbers, 100% for body at 18 to 21px. Colour as information, named from an Indian home: neel indigo #253075 (Co-helper's voice, headings), haldi turmeric #E9A81C (the parent's voice and the two 'haan' dots), sindoor #B3261E (stop and risk only), neem #2D6A4F (done, verified), kagaz paper #FFFDF8. Motion: one orchestrated moment, the phones playing a real flow; no entrance animations. Rejected: the default 'warm Indian' look (cream, clay accent, serif) and a feature card kit. Chose this in the design plan instead of design-shotgun. Tokens in website/src/styles/tokens.css
- 2026-11-28 05:34 human approved commits and merges for this session; work moved to worktree .worktrees/ch-41-landing-page (branch ch-41-landing-page), foundation commit a955b8a (Vite scaffold, deps, tokens, types, content draft, stubs). Split into three parallel agents, each in its own worktree and branch: ch-41-content (content.ts, content tests, ride flow in ta and bn), ch-41-flow (phone mockup, flow player, See it work, family phone), ch-41-sections (all other sections, icons, a11y test). Lead merges, then does screenshots, Lighthouse, fonts and meta
- 2026-11-28 05:47 lead commit ebf5bf5 on ch-41-landing-page: Anek subset to the page's own text by website/scripts/subset-fonts.py (HarfBuzz shaping with every intermediate glyph kept, axes trimmed to wght 400-800 and wdth 75-100): first-paint fonts 73 KB instead of 830 KB (Latin 48, Devanagari 24; Bangla 16 and Tamil 10 load on demand). Verified against the original fonts by rendering all 45 Indic strings at three weight and width settings: 135 rows, at most 1px width difference (the first attempt dropped conjuncts in पक्का, नहीं, নিশ্চিত and পেমেন্ট; fixed by tracing every lookup). src/fonts.test.ts fails when copy adds a character or an Indic run that was not shaped (checked with a probe). Head tags (title, description, Open Graph, Twitter) come from content.ts through a Vite plugin; set SITE_URL at deploy for absolute URLs. public/og-image.png 1200x630, 21 KB. The scratchpad venv used for uharfbuzz is not in the repo
- 2026-11-28 05:58 05:58 merged into main as 6fda07d (website only, 47 files): foundation, content (55bf9ce: rides in hi, ta, bn, en; Bengali grocery; accuracy fixes against the report and plan), sections (c0499a2: header, hero, problem, how it works, features with icons, families band, safety, comparison table, built with, roadmap, footer), subset fonts regenerated (b7366a8, 192 Indic rows verified). tsc clean, vitest 30 passed and 1 skipped (content 20, fonts 2, a11y 8), build ok. Subagent commits were blocked by their permission check; the lead committed their work in this session under the human's session approval, after reviewing each diff
- 2026-11-28 05:58 stopped at 05:57 IST on the human's instruction. NOT DONE: the flow agent (phone mockup, flow player, See it work, family phone) produced no files before the stop, so the hero phone, See it work and the family phone are still the foundation stubs; its worktree .worktrees/ch-41-flow is clean at a955b8a. Also left: name breaks at its hyphen in running text ('Co-' / 'helper', fix with a word joiner or nowrap span), the 360px check (use a 360px iframe, headless Chrome will not size a window that narrow), feature icons render small, visual polish, Lighthouse, deploy. Native review needed for every Tamil and Bengali line. Integration branch ch-41-landing-page stays for the next round
- 2026-11-29 23:36 status -> in_review: Interactive hero, ride/grocery/reminder walkthroughs and family preview complete. Production build and 33 tests pass (one optional video URL test skipped). Chrome checked 360/768/1440 px. Mobile Lighthouse 91 performance, 100 accessibility, 100 best practices, 100 SEO. Owner hosting choice and native Tamil/Bengali review remain.
