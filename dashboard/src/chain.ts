import { verifyChain } from "@contracts/hash.ts";
import type { ActionRow } from "@contracts/types.ts";

export type ChainResult = { ok: boolean; brokenAtSeq: number | null };

/**
 * Checks the whole log in the browser with the same hash.ts that log-action
 * used to chain it. `events` is the full log, ascending by seq, as mergeEvents
 * returns it. Feed rows carry no family_id, but every hash covers it, so it is
 * added back from the family the feed belongs to.
 *
 * On top of verifyChain, the dashboard always holds the log from its first row,
 * so the log must start at seq 1 and have no gaps. That catches rows removed at
 * the start, which a mid-chain feed page could not reveal.
 * Returns the seq of the first row that fails.
 */
export async function chainStatus(familyId: string, events: ActionRow[]): Promise<ChainResult> {
  const gapAt = firstGap(events);
  const chain = await verifyChain(events.map((e) => ({ ...e, family_id: familyId })));
  const breaks = [gapAt, chain.brokenAtSeq].filter((s): s is number => s !== null);
  return breaks.length === 0 ? { ok: true, brokenAtSeq: null } : { ok: false, brokenAtSeq: Math.min(...breaks) };
}

function firstGap(events: ActionRow[]): number | null {
  for (let i = 0; i < events.length; i++) {
    const expected = i === 0 ? 1 : events[i - 1].seq + 1;
    if (events[i].seq !== expected) return events[i].seq;
  }
  return null;
}
