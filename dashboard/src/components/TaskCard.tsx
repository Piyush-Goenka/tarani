import type { ActionRow } from "@contracts/types.ts";
import { groupLabel, isRehearsal, type TaskGroup, taskStatus } from "../group.ts";
import { riskLabel } from "../risk.ts";
import { eventTime, formatClock, formatDay } from "../time.ts";

const STATUS_CLASS: Record<string, string> = {
  Done: "chip-done",
  Failed: "chip-failed",
  Stopped: "chip-stopped",
  "In progress": "chip-progress",
};

/**
 * One timeline card. A task lists its steps oldest first, each with its time,
 * summary_en, and summary_parent in a smaller font. A standalone event is a
 * one-step card. `brokenAtSeq` marks the entry the chain check flagged.
 */
export function TaskCard({ group, now, brokenAtSeq = null }: { group: TaskGroup; now: Date; brokenAtSeq?: number | null }) {
  const first = group.events[0];
  const startedAt = eventTime(first);
  const standalone = group.taskId === null;
  const status = taskStatus(group);
  const risk = riskLabel(group.risk);
  return (
    <article className={`card risk-${group.risk}`}>
      <header className="card-head">
        <p className="eyebrow">
          <span className="eyebrow-label">{groupLabel(group)}</span>
          <time dateTime={startedAt}>{`${formatDay(startedAt, now)}, ${formatClock(startedAt)}`}</time>
          {standalone && <span className="seq">{`#${first.seq}`}</span>}
        </p>
        <div className="chips">
          {risk && <span className={`chip chip-${group.risk}`}>{`${risk} risk`}</span>}
          {isRehearsal(group) && (
            <span className="chip chip-rehearsal" title="Practice run: stopped one tap before the real order or booking">
              Rehearsal
            </span>
          )}
          {status && <span className={`chip ${STATUS_CLASS[status] ?? "chip-progress"}`}>{status}</span>}
        </div>
        {!standalone && <h3 className="card-title">{group.title}</h3>}
      </header>
      {standalone ? (
        <StepText event={first} flagged={first.seq === brokenAtSeq} />
      ) : (
        <ol className="steps">
          {group.events.map((e) => (
            <li key={e.seq} className={`step risk-${e.risk}`}>
              <p className="step-meta">
                <time dateTime={eventTime(e)}>{formatClock(eventTime(e))}</time>
                <span className="seq">{`#${e.seq}`}</span>
              </p>
              <StepText event={e} flagged={e.seq === brokenAtSeq} />
            </li>
          ))}
        </ol>
      )}
    </article>
  );
}

function StepText({ event, flagged }: { event: ActionRow; flagged: boolean }) {
  return (
    <div className={flagged ? "step-text is-flagged" : "step-text"}>
      {flagged && <p className="flag">Does not match the log</p>}
      <p className="step-en">{event.summary_en}</p>
      {event.summary_parent && (
        <p className="parent-text" lang={event.parent_language}>
          {event.summary_parent}
        </p>
      )}
    </div>
  );
}
