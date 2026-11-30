type Counts = { taken: number; missed: number; pending: number };

/** Today's medicine reminders (the day in India): taken, missed and still waiting. */
export function RemindersToday({ counts }: { counts: Counts }) {
  return (
    <section className="panel" aria-labelledby="reminders-heading">
      <h2 id="reminders-heading" className="panel-heading">
        Today's reminders
      </h2>
      <dl className="tiles">
        <div className="tile tile-taken">
          <dt>Taken</dt>
          <dd>{counts.taken}</dd>
        </div>
        <div className={counts.missed > 0 ? "tile tile-missed is-alert" : "tile tile-missed"}>
          <dt>Missed</dt>
          <dd>{counts.missed}</dd>
        </div>
        <div className="tile tile-pending">
          <dt>Pending</dt>
          <dd>{counts.pending}</dd>
        </div>
      </dl>
    </section>
  );
}
