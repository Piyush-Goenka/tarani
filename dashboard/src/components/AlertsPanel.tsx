import type { ActionRow } from "@contracts/types.ts";
import { eventTime, formatClock, formatDay } from "../time.ts";

const MAX_SHOWN = 5;

/** High-risk events, newest first: the ones that also reach the family phones. */
export function AlertsPanel({ alerts, now }: { alerts: ActionRow[]; now: Date }) {
  const hidden = alerts.length - MAX_SHOWN;
  return (
    <section className={alerts.length > 0 ? "panel alerts has-alerts" : "panel alerts"} aria-labelledby="alerts-heading">
      <h2 id="alerts-heading" className="panel-heading">
        Alerts
        {alerts.length > 0 && <span className="count">{alerts.length}</span>}
      </h2>
      {alerts.length === 0 ? (
        <p className="calm">No alerts. Nothing needs your attention right now.</p>
      ) : (
        <ul className="alert-list">
          {alerts.slice(0, MAX_SHOWN).map((e) => (
            <li key={e.seq} className="alert">
              <p className="alert-when">
                <time dateTime={eventTime(e)}>{`${formatDay(eventTime(e), now)}, ${formatClock(eventTime(e))}`}</time>
                <span className="seq">{`#${e.seq}`}</span>
              </p>
              <p className="alert-text">{e.summary_en}</p>
              {e.summary_parent && (
                <p className="parent-text" lang={e.parent_language}>
                  {e.summary_parent}
                </p>
              )}
            </li>
          ))}
        </ul>
      )}
      {hidden > 0 && <p className="more">{`${hidden} older ${hidden === 1 ? "alert is" : "alerts are"} in the activity list.`}</p>}
    </section>
  );
}
