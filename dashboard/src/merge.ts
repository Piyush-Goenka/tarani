import type { ActionRow } from "@contracts/types.ts";

/**
 * Adds newly fetched rows to the ones already shown: one row per seq, ascending.
 * The log is append-only, so when a seq arrives again the copy already held is
 * kept, and a later, different copy of the same row cannot replace it quietly.
 */
export function mergeEvents(current: ActionRow[], incoming: ActionRow[]): ActionRow[] {
  const bySeq = new Map<number, ActionRow>();
  for (const row of current) if (!bySeq.has(row.seq)) bySeq.set(row.seq, row);
  for (const row of incoming) if (!bySeq.has(row.seq)) bySeq.set(row.seq, row);
  return [...bySeq.values()].sort((a, b) => a.seq - b.seq);
}
