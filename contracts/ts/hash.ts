// Hash chain for the append-only `actions` log (plan > Contracts v1 > Hash chain).
//
// log-action (CH-34) chains every row with chainHash, and the family dashboard
// (CH-40) re-checks the chain with verifyChain in the browser, so both sides run
// this same file. Keep it portable: no imports and no Deno or Node APIs, only
// standard JavaScript plus a global Web Crypto (`crypto.subtle`), which Deno,
// Node 20+ and browsers on HTTPS or localhost provide. CH-03's sync-contracts.sh
// copies it byte for byte into supabase/functions/_shared/contracts/.
//
// The format is frozen: changing what these functions produce breaks every
// stored chain. The hash covers family_id and every ActionRow field except
// prev_hash and hash. task_id and client_ts joined on 2026-11-28 (approved by the
// human), so moving an event to another task or changing its phone time also
// breaks the chain.

/** prev_hash of the row with seq 1: "0" repeated 64 times. */
export const GENESIS_HASH: string = "0".repeat(64);

/** The fields of an actions row that the hash covers, in canonical order. */
export type HashInput = {
  family_id: string;
  seq: number;
  event_id: string;
  task_id: string | null;
  kind: string;
  risk: string;
  summary_en: string;
  summary_parent: string | null;
  parent_language: string;
  payload: Record<string, unknown>;
  client_ts: string;
  server_ts: string;
};

/**
 * JSON text with object keys sorted at every depth and no whitespace.
 * Keys sort with the plain `Object.keys(o).sort()` (UTF-16 code unit order) and
 * arrays keep their order. Everything else follows JSON.stringify: strings and
 * numbers serialize exactly as it does, toJSON is honoured, keys whose value is
 * undefined (or a function or symbol) are omitted, and such values inside arrays
 * become null. A top-level undefined gives "null", so the result is always text.
 */
export function stableStringify(value: unknown): string {
  return serialize(value, "") ?? "null";
}

function serialize(value: unknown, key: string): string | undefined {
  if (
    value !== null && typeof value === "object" &&
    typeof (value as { toJSON?: unknown }).toJSON === "function"
  ) {
    value = (value as { toJSON: (key: string) => unknown }).toJSON(key);
  }
  if (value === null || typeof value !== "object") {
    // Primitives: JSON.stringify returns undefined for undefined, functions
    // and symbols, which the callers below drop or turn into null.
    return JSON.stringify(value);
  }
  if (Array.isArray(value)) {
    const items = value.map((item, i) => serialize(item, String(i)) ?? "null");
    return "[" + items.join(",") + "]";
  }
  const record = value as Record<string, unknown>;
  const members: string[] = [];
  for (const k of Object.keys(record).sort()) {
    const text = serialize(record[k], k);
    if (text !== undefined) members.push(JSON.stringify(k) + ":" + text);
  }
  return "{" + members.join(",") + "}";
}

/**
 * The exact text that is hashed for a row: a JSON array of the HashInput fields
 * in the order of the type above. A null task_id or summary_parent counts as "".
 * The payload is stableStringified and then embedded as a JSON string, so it is
 * escaped twice.
 */
export function canonicalRow(row: HashInput): string {
  return JSON.stringify([
    row.family_id,
    row.seq,
    row.event_id,
    row.task_id ?? "",
    row.kind,
    row.risk,
    row.summary_en,
    row.summary_parent ?? "",
    row.parent_language,
    stableStringify(row.payload),
    row.client_ts,
    row.server_ts,
  ]);
}

/** Lowercase hex SHA-256 of the UTF-8 bytes of prevHash + "|" + canonicalRow(row). */
export async function chainHash(
  prevHash: string,
  row: HashInput,
): Promise<string> {
  const bytes = new TextEncoder().encode(prevHash + "|" + canonicalRow(row));
  const digest = new Uint8Array(await crypto.subtle.digest("SHA-256", bytes));
  let hex = "";
  for (const byte of digest) hex += byte.toString(16).padStart(2, "0");
  return hex;
}

/**
 * Checks rows in the order given. A row is bad when its stored hash is not
 * chainHash(prev_hash, row), when it does not link to the row before it
 * (prev_hash !== previous.hash), or when it has seq 1 and a prev_hash other than
 * GENESIS_HASH. The first row of the list may start mid-chain (a feed page after
 * after_seq), so GENESIS_HASH is enforced only for seq 1. An empty list is ok.
 * Returns the seq of the first bad row.
 */
export async function verifyChain(
  rows: (HashInput & { prev_hash: string; hash: string })[],
): Promise<{ ok: boolean; brokenAtSeq: number | null }> {
  for (let i = 0; i < rows.length; i++) {
    const row = rows[i];
    const linked = i === 0 || row.prev_hash === rows[i - 1].hash;
    const rooted = row.seq !== 1 || row.prev_hash === GENESIS_HASH;
    if (
      !linked || !rooted || (await chainHash(row.prev_hash, row)) !== row.hash
    ) {
      return { ok: false, brokenAtSeq: row.seq };
    }
  }
  return { ok: true, brokenAtSeq: null };
}
