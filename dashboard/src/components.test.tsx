import type { ReactNode } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { expect, test } from "vitest";
import { DEMO_FEED, DEMO_NOW, tamperForDemo } from "./api.ts";
import App, { Dashboard, type DashboardProps } from "./App.tsx";
import { AlertsPanel } from "./components/AlertsPanel.tsx";
import { ChainBadge } from "./components/ChainBadge.tsx";
import { LastSeen } from "./components/LastSeen.tsx";
import { RemindersToday } from "./components/RemindersToday.tsx";
import { TaskCard } from "./components/TaskCard.tsx";
import { groupByTask } from "./group.ts";
import { highRiskNewestFirst } from "./risk.ts";

const html = (node: ReactNode) => renderToStaticMarkup(node);
// The visible text: tags removed and the entities React writes turned back.
const text = (node: ReactNode) =>
  html(node)
    .replace(/<[^>]+>/g, " ")
    .replace(/&#x27;/g, "'")
    .replace(/&quot;/g, '"')
    .replace(/&amp;/g, "&")
    .replace(/\s+/g, " ");

const demoProps: DashboardProps = {
  family: DEMO_FEED.family,
  events: DEMO_FEED.events,
  lastSeen: DEMO_FEED.last_seen,
  chain: { state: "intact", checked: 13 },
  now: DEMO_NOW,
  demo: true,
  problem: null,
};

test("without a key the page asks to be opened from the app", () =>
  expect(text(<App search="" />)).toContain("Open this page from the Co-helper app"));

test("the chain badge always says what it means in words", () => {
  expect(text(<ChainBadge state={{ state: "intact", checked: 13 }} />)).toContain("Log intact All 13 entries checked");
  expect(text(<ChainBadge state={{ state: "changed", atSeq: 2 }} />)).toContain("Log changed at #2");
  expect(text(<ChainBadge state={{ state: "checking" }} />)).toContain("Checking the log");
  expect(text(<ChainBadge state={{ state: "unavailable" }} />)).toContain("Log not checked");
});

test("last seen is relative to now", () => {
  expect(text(<LastSeen lastSeen={DEMO_FEED.last_seen} now={DEMO_NOW} />)).toContain("Phone last seen 2 min ago");
  expect(text(<LastSeen lastSeen={null} now={DEMO_NOW} />)).toContain("Phone not seen yet");
});

test("a task card lists each step with its time and the parent's language below", () => {
  const [, grocery] = groupByTask(DEMO_FEED.events);
  const card = html(<TaskCard group={grocery} now={DEMO_NOW} />);
  expect(text(<TaskCard group={grocery} now={DEMO_NOW} />)).toContain(
    "10:15 AM #5 Started grocery order (rehearsal): 1 kg capsicum on Blinkit",
  );
  expect(card).toContain("Rehearsal");
  expect(card).toContain('<p class="parent-text" lang="hi">अभ्यास पूरा हुआ। असली ऑर्डर नहीं किया गया।</p>');
});

test("a high-risk card says so in words", () => {
  const missed = groupByTask(DEMO_FEED.events)[2];
  expect(text(<TaskCard group={missed} now={DEMO_NOW} />)).toContain("High risk");
});

test("alerts show the missed medicine, and say so when there are none", () => {
  expect(text(<AlertsPanel alerts={highRiskNewestFirst(DEMO_FEED.events)} now={DEMO_NOW} />)).toContain(
    "Today, 9:20 AM #4 Missed medicine: Sugar ki dawai",
  );
  expect(text(<AlertsPanel alerts={[]} now={DEMO_NOW} />)).toContain("No alerts");
});

test("reminders show each count with its word", () =>
  expect(text(<RemindersToday counts={{ taken: 1, missed: 1, pending: 0 }} />)).toContain(
    "Taken 1 Missed 1 Pending 0",
  ));

test("the demo dashboard shows the header, badge, alerts, reminders and timeline", () => {
  const page = text(<Dashboard {...demoProps} />);
  for (const part of [
    "Asha's Co-helper",
    "Phone last seen 2 min ago",
    "Log intact",
    "Missed medicine: Sugar ki dawai",
    "Today's reminders",
    "Auto ride to Hanuman Mandir",
    "Sample data",
  ]) {
    expect(page).toContain(part);
  }
});

test("a changed log flags the entry the badge names", () => {
  const page = text(
    <Dashboard
      {...demoProps}
      events={tamperForDemo(DEMO_FEED.events, 2)}
      chain={{ state: "changed", atSeq: 2 }}
    />,
  );
  expect(page).toContain("Log changed at #2");
  expect(page).toContain("Does not match the log Medicine taken: BP ki dawai (edited)");
});
