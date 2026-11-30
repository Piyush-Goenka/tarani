// Tests for contracts/ts/hash.ts, the hash chain behind the append-only actions log.
// Run from contracts/: deno test --allow-read ts/hash_test.ts
import { assert, assertEquals } from "@std/assert";
import {
  canonicalRow,
  chainHash,
  GENESIS_HASH,
  type HashInput,
  stableStringify,
  verifyChain,
} from "./hash.ts";

type Vector = {
  prev_hash: string;
  row: HashInput;
  canonical: string;
  hash: string;
};
type ChainRow = HashInput & { prev_hash: string; hash: string };
type DemoFeed = {
  family: { id: string };
  events:
    (Omit<HashInput, "family_id"> & { prev_hash: string; hash: string })[];
};

async function readFixture<T>(name: string): Promise<T> {
  const url = new URL(`../fixtures/${name}`, import.meta.url);
  return JSON.parse(await Deno.readTextFile(url)) as T;
}

// Frozen vectors: their canonical strings and hashes were computed outside
// TypeScript (Python 3 and shasum), so these tests check hash.ts against an
// independent implementation of the plan's definition.
const vectors: Vector[] =
  (await readFixture<{ vectors: Vector[] }>("hash-vectors.json")).vectors;

// The vectors as stored rows, each carrying its prev_hash and hash.
const chain: ChainRow[] = vectors.map((v) => ({
  ...v.row,
  prev_hash: v.prev_hash,
  hash: v.hash,
}));

// A copy of `rows` where the row with this seq has `change` applied but keeps
// its stored hash, as if someone edited the database row.
function withChange(
  rows: ChainRow[],
  seq: number,
  change: Partial<HashInput>,
): ChainRow[] {
  return rows.map((r) => (r.seq === seq ? { ...r, ...change } : r));
}

function withSummary(rows: ChainRow[], seq: number, text: string): ChainRow[] {
  return withChange(rows, seq, { summary_en: text });
}

// The card's five tests (CH-01 step 9).

Deno.test("stableStringify sorts keys at every depth", () =>
  assertEquals(
    stableStringify({ b: 1, a: { d: 2, c: [3, { f: 1, e: 2 }] } }),
    '{"a":{"c":[3,{"e":2,"f":1}],"d":2},"b":1}',
  ));

Deno.test("canonicalRow matches the frozen vectors", () => {
  for (const v of vectors) assertEquals(canonicalRow(v.row), v.canonical);
});

Deno.test("chainHash matches hashes computed outside TypeScript", async () => {
  for (const v of vectors) {
    assertEquals(await chainHash(v.prev_hash, v.row), v.hash);
  }
});

Deno.test("verifyChain accepts the vector chain", async () =>
  assertEquals(await verifyChain(chain), { ok: true, brokenAtSeq: null }));

Deno.test("verifyChain reports the first tampered row", async () =>
  assertEquals(await verifyChain(withSummary(chain, 2, "edited")), {
    ok: false,
    brokenAtSeq: 2,
  }));

// Extra tests.

Deno.test("the vectors are three rows chained from GENESIS_HASH", () => {
  assertEquals(GENESIS_HASH, "0".repeat(64));
  assertEquals(chain.map((r) => r.seq), [1, 2, 3]);
  assertEquals(chain[0].prev_hash, GENESIS_HASH);
  assert(chain.some((r) => r.task_id === null), "a vector with no task");
  assert(chain.some((r) => r.task_id !== null), "a vector inside a task");
});

Deno.test("stableStringify escapes and drops undefined like JSON.stringify", () => {
  const value = {
    s: 'say "haan"\n\\ ₹45 दवाई',
    n: [1, 1.5, -0, 1e21, 0.1],
    u: undefined,
    a: [undefined, null, true, "x"],
  };
  assertEquals(
    stableStringify(value),
    JSON.stringify({ a: value.a, n: value.n, s: value.s }),
  );
});

Deno.test("verifyChain detects a broken link", async () => {
  // Row 2 is edited and its own hash recomputed, so row 2 verifies on its own,
  // but row 3's prev_hash still points at the old hash of row 2.
  const edited = { ...chain[1], summary_en: "edited" };
  const rehashed = {
    ...edited,
    hash: await chainHash(edited.prev_hash, edited),
  };
  assertEquals(await verifyChain([chain[0], rehashed, chain[2]]), {
    ok: false,
    brokenAtSeq: 3,
  });
});

Deno.test("verifyChain reports a changed task_id at that seq", async () => {
  const task = chain.find((r) => r.task_id !== null)!.task_id;
  // Attach a standalone event to a task, take an event out of its task, and
  // move an event to another task (which would regroup it on the dashboard).
  const changes: [number, string | null][] = [
    [1, task],
    [2, null],
    [3, "another-task"],
  ];
  for (const [seq, task_id] of changes) {
    assertEquals(await verifyChain(withChange(chain, seq, { task_id })), {
      ok: false,
      brokenAtSeq: seq,
    });
  }
});

Deno.test("verifyChain reports a changed client_ts at that seq", async () => {
  for (const r of chain) {
    const changed = withChange(chain, r.seq, {
      client_ts: "2026-11-28T09:00:00.000+05:30",
    });
    assertEquals(await verifyChain(changed), {
      ok: false,
      brokenAtSeq: r.seq,
    });
  }
});

Deno.test("verifyChain rejects a seq 1 row that does not start at GENESIS_HASH", async () => {
  const first = { ...chain[0], prev_hash: "f".repeat(64) };
  const rehashed = { ...first, hash: await chainHash(first.prev_hash, first) };
  assertEquals(await verifyChain([rehashed]), { ok: false, brokenAtSeq: 1 });
});

Deno.test("verifyChain accepts a page that starts mid-chain", async () =>
  assertEquals(await verifyChain(chain.slice(1)), {
    ok: true,
    brokenAtSeq: null,
  }));

Deno.test("verifyChain accepts an empty list", async () =>
  assertEquals(await verifyChain([]), { ok: true, brokenAtSeq: null }));

Deno.test("the demo family feed verifies and starts at GENESIS_HASH", async () => {
  const demo = await readFixture<DemoFeed>("family-feed.response.demo.json");
  assertEquals(demo.events[0].prev_hash, GENESIS_HASH);
  assertEquals(
    await verifyChain(
      demo.events.map((e) => ({ ...e, family_id: demo.family.id })),
    ),
    { ok: true, brokenAtSeq: null },
  );
});
