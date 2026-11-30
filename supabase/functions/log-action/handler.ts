// POST /log-action with x-device-token (plan > Contracts v1 > Endpoints and Hash chain): appends
// one event from the parent's phone to the family's append-only, hash-chained log.
// - The phone resends an event with the same event_id until it gets an answer (its offline queue,
//   CH-24). An event_id the family already has is answered with the stored row's seq and hash and
//   duplicate: true, so it is never stored, and never alerted, twice.
// - seq and prev_hash continue from the family's last row. When another request stores that seq
//   first, insertAction answers "conflict" (the unique (family_id, seq) and (family_id, event_id)
//   constraints), and the append starts over from the duplicate check, at most INSERT_TRIES times.
// - Risk "high" events go to the family's phones through deps.alerter (plan > Decisions 9).
// - Once the row is stored, nothing fails the request: an alerter or touchDevice error is logged
//   and the phone still gets its 200. A 500 then would make the phone resend the event, which
//   would come back as a duplicate, and the alert would never go out.
import { requireDevice } from "../_shared/auth.ts";
import { chainHash, GENESIS_HASH } from "../_shared/contracts/hash.ts";
import type { ActionRow, LogActionResponse, LogEvent } from "../_shared/contracts/types.ts";
import type { Deps } from "../_shared/deps.ts";
import { errorResponse, json, readJson } from "../_shared/http.ts";
import { toActionRow } from "../_shared/repo.ts";

/** insertAction attempts per request. After that the request fails with 500 and the phone resends later. */
const INSERT_TRIES = 3;

export async function handle(req: Request, deps: Deps): Promise<Response> {
  try {
    const { deviceId, familyId } = await requireDevice(req, deps.repo);
    const event = await readJson(req, "log-event", "request");
    for (let attempt = 1; attempt <= INSERT_TRIES; attempt++) {
      const stored = await deps.repo.actionByEventId(familyId, event.event_id);
      if (stored) {
        const duplicate: LogActionResponse = { seq: stored.seq, hash: stored.hash, alerted: false, duplicate: true };
        return json(200, duplicate);
      }
      const row = await nextRow(deps, familyId, event);
      if ((await deps.repo.insertAction({ ...row, family_id: familyId, device_id: deviceId })) === "ok") {
        await touchDevice(deps, deviceId, row.server_ts);
        const alerted = row.risk === "high" ? await alertFamily(deps, familyId, row) : false;
        return json(200, { seq: row.seq, hash: row.hash, alerted, duplicate: false } satisfies LogActionResponse);
      }
    }
    throw new Error(`log-action: insertAction answered "conflict" ${INSERT_TRIES} times in a row`);
  } catch (err) {
    return errorResponse(err);
  }
}

/** The event as the family's next row: seq and prev_hash continue the chain, and hash seals it. */
async function nextRow(deps: Deps, familyId: string, event: LogEvent): Promise<ActionRow> {
  const last = await deps.repo.lastAction(familyId);
  const seq = (last?.seq ?? 0) + 1;
  const prev_hash = last?.hash ?? GENESIS_HASH;
  const server_ts = deps.now().toISOString();
  const hash = await chainHash(prev_hash, { ...event, family_id: familyId, seq, server_ts });
  return toActionRow({ ...event, seq, server_ts, prev_hash, hash });
}

/** Records the phone's request for family-feed's last_seen. The row is stored already, so a failure is only logged. */
async function touchDevice(deps: Deps, deviceId: string, atIso: string): Promise<void> {
  try {
    await deps.repo.touchDevice(deviceId, atIso);
  } catch (err) {
    console.error("log-action: touchDevice failed; the event is stored:", err);
  }
}

/** Pushes the event to the family's phones. True when a push went out; an error is logged and counts as false. */
async function alertFamily(deps: Deps, familyId: string, row: ActionRow): Promise<boolean> {
  try {
    const family = await deps.repo.familyById(familyId);
    if (!family) throw new Error(`no family ${familyId}`);
    return await deps.alerter.alert(family, row);
  } catch (err) {
    console.error("log-action: the alert failed; the event is stored:", err);
    return false;
  }
}
