import { formatClock, formatDay, relativeTime } from "../time.ts";

/** "Phone last seen 2 min ago": the last request from the parent's phone. */
export function LastSeen({ lastSeen, now }: { lastSeen: string | null; now: Date }) {
  if (!lastSeen) return <p className="last-seen">Phone not seen yet</p>;
  return (
    <p className="last-seen">
      Phone last seen{" "}
      <time dateTime={lastSeen} title={`${formatDay(lastSeen, now)}, ${formatClock(lastSeen)} IST`}>
        {relativeTime(lastSeen, now)}
      </time>
    </p>
  );
}
