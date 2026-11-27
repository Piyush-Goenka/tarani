import type { ActionRow, EventKind, Risk } from "@contracts/types.ts";
import { maxRisk } from "./risk.ts";
import { dayKey } from "./time.ts";

/** One card on the timeline: a task's events, or a single event that has no task. */
export type TaskGroup = { taskId: string | null; events: ActionRow[]; title: string; risk: Risk; lastTs: string };

const bySeq = (a: ActionRow, b: ActionRow) => a.seq - b.seq;

/**
 * Groups the log into timeline cards, newest first (by each card's latest seq).
 * Events without a task_id stand alone. Inside a card the steps run oldest first.
 */
export function groupByTask(events: ActionRow[]): TaskGroup[] {
  const runs: ActionRow[][] = [];
  const tasks = new Map<string, ActionRow[]>();
  for (const e of [...events].sort(bySeq)) {
    if (!e.task_id) {
      runs.push([e]);
      continue;
    }
    let run = tasks.get(e.task_id);
    if (!run) {
      run = [];
      tasks.set(e.task_id, run);
      runs.push(run);
    }
    run.push(e);
  }
  return runs.map(toGroup).sort((a, b) => lastSeq(b) - lastSeq(a));
}

function toGroup(rows: ActionRow[]): TaskGroup {
  const taskId = rows[0].task_id || null;
  return {
    taskId,
    events: rows,
    title: taskId === null ? rows[0].summary_en : taskTitle(rows),
    risk: maxRisk(rows.map((r) => r.risk)),
    lastTs: rows[rows.length - 1].server_ts,
  };
}

function lastSeq(group: TaskGroup): number {
  return group.events[group.events.length - 1].seq;
}

// "Started auto ride to Hanuman Mandir" becomes "Auto ride to Hanuman Mandir".
// Without a task_started row (a task cut off by paging), the first step's summary.
function taskTitle(rows: ActionRow[]): string {
  const started = rows.find((r) => r.kind === "task_started");
  if (!started) return rows[0].summary_en;
  const text = started.summary_en.replace(/^started\s+/i, "");
  return text ? text.charAt(0).toUpperCase() + text.slice(1) : started.summary_en;
}

/** A task run in rehearsal mode, which stops one tap before the irreversible step. */
export function isRehearsal(group: TaskGroup): boolean {
  return (
    group.taskId !== null &&
    group.events.some(
      (e) => e.payload?.rehearsal === true || (e.kind === "action_blocked" && e.payload?.reason === "REHEARSAL_STOP"),
    )
  );
}

const TERMINAL: Partial<Record<EventKind, string>> = {
  task_done: "Done",
  task_failed: "Failed",
  task_stopped: "Stopped",
};

/** "Done", "Failed", "Stopped" or "In progress" for a task; null for a standalone event. */
export function taskStatus(group: TaskGroup): string | null {
  if (group.taskId === null) return null;
  for (let i = group.events.length - 1; i >= 0; i--) {
    const label = TERMINAL[group.events[i].kind];
    if (label) return label;
  }
  return "In progress";
}

const INTENT_LABELS: Record<string, string> = {
  ride: "Ride",
  grocery: "Grocery",
  route: "Route",
  form: "Form",
  scam_check: "Scam check",
  reminder_ack: "Reminder",
};
const KIND_LABELS: Partial<Record<EventKind, string>> = {
  reminder_fired: "Reminder",
  reminder_taken: "Reminder",
  reminder_missed: "Reminder",
  scam_flagged: "Scam check",
  setup_changed: "Setup",
};

/** A short category for a card: the task's intent, or the kind of a standalone event. */
export function groupLabel(group: TaskGroup): string {
  if (group.taskId === null) return KIND_LABELS[group.events[0].kind] ?? "Update";
  const intent = group.events.map((e) => e.payload?.intent).find((i) => typeof i === "string");
  return (typeof intent === "string" && INTENT_LABELS[intent]) || "Task";
}

type ReminderState = "pending" | "taken" | "missed";
const REMINDER_STATE: Partial<Record<EventKind, ReminderState>> = {
  reminder_fired: "pending",
  reminder_taken: "taken",
  reminder_missed: "missed",
};

/**
 * Today's reminders (the day in India): each occurrence counts once, by its
 * latest answer. An occurrence is a reminder_id plus the fired_at that every
 * reminder_* payload carries. A late "taken" after "missed" counts as taken,
 * and a reminder that fired with no answer yet is pending.
 */
export function remindersToday(events: ActionRow[], now: Date): { taken: number; missed: number; pending: number } {
  const today = dayKey(now);
  const occurrences = new Map<string, ReminderState>();
  for (const e of [...events].sort(bySeq)) {
    const state = REMINDER_STATE[e.kind];
    if (!state) continue;
    const firedMs = Date.parse(String(e.payload?.fired_at ?? ""));
    const hasFiredAt = !Number.isNaN(firedMs);
    const when = hasFiredAt ? firedMs : Date.parse(e.server_ts);
    if (Number.isNaN(when)) continue;
    const day = dayKey(new Date(when));
    if (day !== today) continue;
    const id = `${String(e.payload?.reminder_id ?? "")}@${hasFiredAt ? firedMs : day}`;
    if (state === "pending" && occurrences.has(id)) continue; // firing again never undoes an answer
    occurrences.set(id, state);
  }
  const counts = { taken: 0, missed: 0, pending: 0 };
  for (const state of occurrences.values()) counts[state]++;
  return counts;
}
