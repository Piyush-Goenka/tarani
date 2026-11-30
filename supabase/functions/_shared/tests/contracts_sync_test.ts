// The Edge Functions import the contracts from _shared/contracts/, a copy that
// supabase/sync-contracts.sh makes of contracts/ (plan > Backend shapes). These tests fail
// while the copy is stale, incomplete or holds extra files. Fix a failure by running
// supabase/sync-contracts.sh, never by editing the copies.
import { assert, assertEquals } from "@std/assert";

const CONTRACTS = new URL("../../../../contracts/", import.meta.url);
const SYNCED = new URL("../contracts/", import.meta.url);
const FIX = "run supabase/sync-contracts.sh";

/** File names in a directory, or [] when it does not exist. */
function filesIn(dir: URL): string[] {
  try {
    return [...Deno.readDirSync(dir)].filter((e) => e.isFile).map((e) => e.name).sort();
  } catch (e) {
    if (e instanceof Deno.errors.NotFound) return [];
    throw e;
  }
}

/**
 * What sync-contracts.sh copies, by the name of the copy: schemas/*.json, allowlist.json and
 * ts/*.ts except the *_test.ts files (they read fixtures relative to their own folder).
 */
function expectedSources(): Map<string, URL> {
  const sources = new Map<string, URL>();
  for (const name of filesIn(new URL("schemas/", CONTRACTS))) {
    if (name.endsWith(".json")) sources.set(name, new URL(`schemas/${name}`, CONTRACTS));
  }
  sources.set("allowlist.json", new URL("allowlist.json", CONTRACTS));
  for (const name of filesIn(new URL("ts/", CONTRACTS))) {
    if (name.endsWith(".ts") && !name.endsWith("_test.ts")) {
      sources.set(name, new URL(`ts/${name}`, CONTRACTS));
    }
  }
  return sources;
}

function sameBytes(a: Uint8Array, b: Uint8Array): boolean {
  return a.length === b.length && a.every((byte, i) => byte === b[i]);
}

Deno.test("every file in _shared/contracts/ is byte-identical to its source in contracts/", () => {
  const sources = expectedSources();
  const copies = filesIn(SYNCED);
  assert(copies.length > 0, `_shared/contracts/ is empty: ${FIX}`);
  const extra = copies.filter((name) => !sources.has(name));
  assertEquals(extra, [], `files with no source in contracts/ (tests and fixtures are not synced): ${FIX}`);
  const stale = copies.filter((name) =>
    !sameBytes(Deno.readFileSync(new URL(name, SYNCED)), Deno.readFileSync(sources.get(name)!))
  );
  assertEquals(stale, [], `copies that differ from contracts/: ${FIX}`);
});

Deno.test("every contract file that should be synced has a copy", () => {
  const copies = new Set(filesIn(SYNCED));
  const missing = [...expectedSources().keys()].filter((name) => !copies.has(name)).sort();
  assertEquals(missing, [], `contract files with no copy in _shared/contracts/: ${FIX}`);
});
