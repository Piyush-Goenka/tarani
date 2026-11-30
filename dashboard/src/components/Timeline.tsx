import type { TaskGroup } from "../group.ts";
import { TaskCard } from "./TaskCard.tsx";

/** Everything Sahay did, one card per task, newest first. */
export function Timeline({ groups, now, brokenAtSeq }: { groups: TaskGroup[]; now: Date; brokenAtSeq: number | null }) {
  return (
    <section className="timeline" aria-labelledby="timeline-heading">
      <h2 id="timeline-heading" className="section-heading">
        Activity
      </h2>
      {groups.length === 0 ? (
        <p className="panel calm">Nothing yet. Each step Sahay takes will show up here.</p>
      ) : (
        <ol className="cards">
          {groups.map((g) => (
            <li key={g.taskId === null ? `seq-${g.events[0].seq}` : `task-${g.taskId}`}>
              <TaskCard group={g} now={now} brokenAtSeq={brokenAtSeq} />
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}
