// MemoryRepo, the in-memory Repo every endpoint test runs against. It mirrors the database's
// constraints (plan > Database), so a handler that passes here behaves the same on Postgres.
import { assert, assertEquals, assertRejects } from "@std/assert";
import type { ActionRow } from "../contracts/types.ts";
import { contractErrors } from "../http.ts";
import type { Family, StoredAction } from "../repo.ts";
import { MemoryRepo } from "../repo_memory.ts";

const FAMILY = "8f3c2a10-5b7e-4d2a-9c1f-0a6b3e9d7c41";
const OTHER_FAMILY = "1d2e3f40-5a6b-4c7d-8e9f-0a1b2c3d4e5f";
const DEVICE = "c4a1e7d2-3b5f-4e8a-9d6c-2f1b0e7a5c93";

/** A real UUID for event n: LogEvent.event_id has format uuid. */
function eventId(n: number): string {
  return `5f0c2b1e-8a3d-4c6f-9b2e-${n.toString(16).padStart(12, "0")}`;
}

/** A stored action row with seq `seq`; `over` replaces any field. */
function row(seq: number, over: Partial<StoredAction> = {}): StoredAction {
  return {
    family_id: FAMILY,
    device_id: null,
    seq,
    event_id: eventId(seq),
    task_id: null,
    kind: "task_step",
    risk: "none",
    summary_en: `Step ${seq}`,
    summary_parent: null,
    parent_language: "hi",
    payload: { step: seq },
    client_ts: "2026-11-28T10:00:00+05:30",
    server_ts: new Date(Date.UTC(2026, 10, 28, 4, 30, seq)).toISOString(),
    prev_hash: "0".repeat(64),
    hash: seq.toString(16).padStart(64, "0"),
    ...over,
  };
}

/** The contract view of a stored row: what listActions and actionByEventId return. */
function contractRow(r: StoredAction): ActionRow {
  const { family_id: _family, device_id: _device, ...rest } = r;
  return rest;
}

async function insertTwiceSameSeq(repo: MemoryRepo): Promise<"ok" | "conflict"> {
  assertEquals(await repo.insertAction(row(1)), "ok");
  return await repo.insertAction(row(1, { event_id: eventId(101) }));
}

async function newFamily(repo: MemoryRepo, n = 1) {
  return await repo.createFamily({
    parent_name: `Parent ${n}`,
    home_language: "hi",
    pair_code: `ABC23${n}`,
    view_key: `view-key-${n}`,
  });
}

// The card's tests (CH-03 step 4).

Deno.test("insertAction reports a conflict on a duplicate seq", async () =>
  assertEquals(await insertTwiceSameSeq(new MemoryRepo()), "conflict"));

Deno.test("listActions returns rows after after_seq in ascending order", async () => {
  const repo = new MemoryRepo();
  for (const seq of [3, 1, 4, 2]) assertEquals(await repo.insertAction(row(seq)), "ok");
  assertEquals((await repo.listActions(FAMILY, 1, 10)).map((r) => r.seq), [2, 3, 4]);
  assertEquals((await repo.listActions(FAMILY, 0, 10)).map((r) => r.seq), [1, 2, 3, 4]);
  assertEquals(await repo.listActions(FAMILY, 4, 10), []);
});

Deno.test("actionByEventId finds a stored row", async () => {
  const repo = new MemoryRepo();
  await repo.insertAction(row(1));
  await repo.insertAction(row(2));
  assertEquals(await repo.actionByEventId(FAMILY, eventId(2)), contractRow(row(2)));
  assertEquals(await repo.actionByEventId(FAMILY, eventId(9)), null);
  assertEquals(await repo.actionByEventId(OTHER_FAMILY, eventId(2)), null);
});

// Actions, further.

Deno.test("insertAction reports a conflict on a duplicate event_id", async () => {
  const repo = new MemoryRepo();
  await repo.insertAction(row(1));
  assertEquals(await repo.insertAction(row(2, { event_id: eventId(1) })), "conflict");
  assertEquals(repo.actions.length, 1);
});

Deno.test("seq and event_id are unique per family, not globally", async () => {
  const repo = new MemoryRepo();
  await repo.insertAction(row(1));
  assertEquals(await repo.insertAction(row(1, { family_id: OTHER_FAMILY })), "ok");
});

Deno.test("listActions honours the limit and returns contract rows only", async () => {
  const repo = new MemoryRepo();
  for (let seq = 1; seq <= 5; seq++) await repo.insertAction(row(seq, { device_id: DEVICE }));
  const rows = await repo.listActions(FAMILY, 0, 2);
  assertEquals(rows, [contractRow(row(1)), contractRow(row(2))]);
  assert(!("family_id" in rows[0]) && !("device_id" in rows[0]));
  assertEquals(await repo.listActions(OTHER_FAMILY, 0, 10), []);
});

Deno.test("stored rows come back as valid contract ActionRows", async () => {
  const repo = new MemoryRepo();
  for (let seq = 1; seq <= 3; seq++) await repo.insertAction(row(seq, { device_id: DEVICE }));
  const rows = await repo.listActions(FAMILY, 0, 10);
  assertEquals(rows.length, 3);
  for (const r of rows) assertEquals(contractErrors("family-feed", "ActionRow", r), [], `seq ${r.seq}`);
});

Deno.test("lastAction returns the highest seq and its hash, or null", async () => {
  const repo = new MemoryRepo();
  assertEquals(await repo.lastAction(FAMILY), null);
  for (const seq of [1, 3, 2]) await repo.insertAction(row(seq));
  assertEquals(await repo.lastAction(FAMILY), { seq: 3, hash: row(3).hash });
  assertEquals(await repo.lastAction(OTHER_FAMILY), null);
});

Deno.test("actionsSince returns rows at or after the time, in seq order", async () => {
  const repo = new MemoryRepo();
  for (const seq of [1, 2, 3]) await repo.insertAction(row(seq));
  const rows = await repo.actionsSince(FAMILY, row(2).server_ts);
  assertEquals(rows.map((r) => r.seq), [2, 3]);
  assertEquals((await repo.actionsSince(FAMILY, "2026-11-27T00:00:00+05:30")).length, 3);
});

Deno.test("forceConflicts makes the next inserts conflict without storing them", async () => {
  const repo = new MemoryRepo();
  repo.forceConflicts = 1;
  assertEquals(await repo.insertAction(row(1)), "conflict");
  assertEquals(await repo.insertAction(row(1)), "ok");
  assertEquals(repo.actions.length, 1);
});

Deno.test("rows go in and come out as copies", async () => {
  const repo = new MemoryRepo();
  const original = row(1);
  await repo.insertAction(original);
  original.payload.step = 99;
  const listed = (await repo.listActions(FAMILY, 0, 10))[0];
  assertEquals(listed.payload, { step: 1 });
  listed.summary_en = "edited";
  assertEquals((await repo.actionByEventId(FAMILY, eventId(1)))?.summary_en, "Step 1");
});

// Families.

Deno.test("families are found by id, view key and pair code", async () => {
  const repo = new MemoryRepo();
  const { id } = await newFamily(repo, 1);
  await newFamily(repo, 2);
  const want: Family = {
    id,
    parent_name: "Parent 1",
    home_language: "hi",
    pair_code: "ABC231",
    view_key: "view-key-1",
    spending_cap_inr: 1500,
  };
  assertEquals(await repo.familyById(id), want);
  assertEquals(await repo.familyByViewKey("view-key-1"), want);
  assertEquals(await repo.familyByPairCode("ABC231"), want);
  assertEquals(await repo.familyById(OTHER_FAMILY), null);
  assertEquals(await repo.familyByViewKey("nope"), null);
  assertEquals(await repo.familyByPairCode("ZZZZZZ"), null);
  assertEquals((await repo.allFamilies()).map((f) => f.parent_name), ["Parent 1", "Parent 2"]);
});

Deno.test("pair codes and view keys are unique", async () => {
  const repo = new MemoryRepo();
  await newFamily(repo, 1);
  const base = { parent_name: "Parent 2", home_language: "ta" as const };
  await assertRejects(() => repo.createFamily({ ...base, pair_code: "ABC231", view_key: "fresh" }));
  await assertRejects(() => repo.createFamily({ ...base, pair_code: "XYZ789", view_key: "view-key-1" }));
});

// Devices.

Deno.test("devices are found by token hash, and lastSeen is the latest touch", async () => {
  const repo = new MemoryRepo();
  const { id: familyId } = await newFamily(repo);
  const a = await repo.createDevice({ family_id: familyId, token_hash: "hash-a", name: "Phone A" });
  const b = await repo.createDevice({ family_id: familyId, token_hash: "hash-b", name: "Phone B" });
  assertEquals(await repo.deviceByTokenHash("hash-b"), { id: b.id, family_id: familyId });
  assertEquals(await repo.deviceByTokenHash("hash-c"), null);
  assertEquals(await repo.lastSeen(familyId), null);
  await repo.touchDevice(a.id, "2026-11-28T04:30:05.000Z");
  await repo.touchDevice(b.id, "2026-11-28T04:31:00.000Z");
  await repo.touchDevice(a.id, "2026-11-28T04:30:59.000Z");
  assertEquals(await repo.lastSeen(familyId), "2026-11-28T04:31:00.000Z");
});

Deno.test("a device needs an existing family and a unique token hash", async () => {
  const repo = new MemoryRepo();
  const { id: familyId } = await newFamily(repo);
  await repo.createDevice({ family_id: familyId, token_hash: "hash-a", name: "Phone A" });
  await assertRejects(() => repo.createDevice({ family_id: familyId, token_hash: "hash-a", name: "Phone B" }));
  await assertRejects(() => repo.createDevice({ family_id: OTHER_FAMILY, token_hash: "hash-z", name: "Phone Z" }));
});

// Members.

Deno.test("members join, are found by token hash, and update their FCM token", async () => {
  const repo = new MemoryRepo();
  const { id: familyId } = await newFamily(repo);
  const rohan = await repo.createMember({
    family_id: familyId,
    display_name: "Rohan",
    member_token_hash: "member-hash-1",
    fcm_token: "fcm-1",
  });
  const meera = await repo.createMember({
    family_id: familyId,
    display_name: "Meera",
    member_token_hash: "member-hash-2",
    fcm_token: null,
  });
  assertEquals(await repo.memberByTokenHash("member-hash-2"), { id: meera.id, family_id: familyId });
  assertEquals(await repo.memberByTokenHash("member-hash-3"), null);
  await repo.updateMemberFcmToken(meera.id, "fcm-2");
  await repo.updateMemberFcmToken(rohan.id, null);
  assertEquals(await repo.membersOf(familyId), [
    { id: rohan.id, display_name: "Rohan", fcm_token: null },
    { id: meera.id, display_name: "Meera", fcm_token: "fcm-2" },
  ]);
  assertEquals(await repo.membersOf(OTHER_FAMILY), []);
});

Deno.test("a member needs an existing family and a unique token hash", async () => {
  const repo = new MemoryRepo();
  const { id: familyId } = await newFamily(repo);
  const member = { family_id: familyId, display_name: "Rohan", member_token_hash: "member-hash-1", fcm_token: null };
  await repo.createMember(member);
  await assertRejects(() => repo.createMember(member));
  await assertRejects(() => repo.createMember({ ...member, family_id: OTHER_FAMILY, member_token_hash: "other" }));
});
