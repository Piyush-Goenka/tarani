// An in-memory Repo for tests. It enforces the same constraints as the migration (unique pair
// codes, view keys and token hashes, foreign keys to families, unique (family_id, seq) and
// (family_id, event_id) on actions), and stores and returns copies, like a database would.
import type { ActionRow, Lang } from "./contracts/types.ts";
import { type Family, type MemberSummary, type Repo, type StoredAction, toActionRow } from "./repo.ts";

export interface MemoryDevice {
  id: string;
  family_id: string;
  token_hash: string;
  name: string;
  last_seen_at: string | null;
}

export interface MemoryMember {
  id: string;
  family_id: string;
  display_name: string;
  member_token_hash: string;
  fcm_token: string | null;
}

export class MemoryRepo implements Repo {
  /** The stored rows, for assertions. Change them only through the Repo methods. */
  readonly families: Family[] = [];
  readonly devices: MemoryDevice[] = [];
  readonly members: MemoryMember[] = [];
  readonly actions: StoredAction[] = [];

  /** While above 0, each insertAction returns "conflict" without storing and counts this down. */
  forceConflicts = 0;

  createFamily(i: { parent_name: string; home_language: Lang; pair_code: string; view_key: string }) {
    if (this.families.some((f) => f.pair_code === i.pair_code)) return fail("duplicate pair_code");
    if (this.families.some((f) => f.view_key === i.view_key)) return fail("duplicate view_key");
    const id = crypto.randomUUID();
    const { parent_name, home_language, pair_code, view_key } = i;
    this.families.push({ id, parent_name, home_language, pair_code, view_key, spending_cap_inr: 1500 });
    return Promise.resolve({ id });
  }

  createDevice(i: { family_id: string; token_hash: string; name: string }) {
    if (!this.hasFamily(i.family_id)) return fail("devices.family_id: no such family");
    if (this.devices.some((d) => d.token_hash === i.token_hash)) return fail("duplicate token_hash");
    const id = crypto.randomUUID();
    this.devices.push({ id, family_id: i.family_id, token_hash: i.token_hash, name: i.name, last_seen_at: null });
    return Promise.resolve({ id });
  }

  deviceByTokenHash(hash: string) {
    const d = this.devices.find((d) => d.token_hash === hash);
    return Promise.resolve(d ? { id: d.id, family_id: d.family_id } : null);
  }

  touchDevice(id: string, atIso: string) {
    const d = this.devices.find((d) => d.id === id);
    if (d) d.last_seen_at = atIso;
    return Promise.resolve();
  }

  lastSeen(family_id: string) {
    let latest: string | null = null;
    for (const d of this.devices) {
      if (d.family_id !== family_id || d.last_seen_at === null) continue;
      if (latest === null || Date.parse(d.last_seen_at) > Date.parse(latest)) latest = d.last_seen_at;
    }
    return Promise.resolve(latest);
  }

  familyById(id: string) {
    return this.findFamily((f) => f.id === id);
  }

  familyByViewKey(key: string) {
    return this.findFamily((f) => f.view_key === key);
  }

  familyByPairCode(code: string) {
    return this.findFamily((f) => f.pair_code === code);
  }

  allFamilies() {
    return Promise.resolve(this.families.map(copy));
  }

  lastAction(family_id: string) {
    const rows = this.actionsOf(family_id);
    const last = rows[rows.length - 1];
    return Promise.resolve(last ? { seq: last.seq, hash: last.hash } : null);
  }

  actionByEventId(family_id: string, event_id: string) {
    const row = this.actions.find((a) => a.family_id === family_id && a.event_id === event_id);
    return Promise.resolve(row ? copy(toActionRow(row)) : null);
  }

  insertAction(row: ActionRow & { family_id: string; device_id: string | null }): Promise<"ok" | "conflict"> {
    if (this.forceConflicts > 0) {
      this.forceConflicts--;
      return Promise.resolve("conflict");
    }
    const taken = this.actions.some((a) =>
      a.family_id === row.family_id && (a.seq === row.seq || a.event_id === row.event_id)
    );
    if (taken) return Promise.resolve("conflict");
    this.actions.push(copy({ ...toActionRow(row), family_id: row.family_id, device_id: row.device_id }));
    return Promise.resolve("ok");
  }

  listActions(family_id: string, after_seq: number, limit: number) {
    const rows = this.actionsOf(family_id).filter((a) => a.seq > after_seq).slice(0, Math.max(0, limit));
    return Promise.resolve(rows.map((a) => copy(toActionRow(a))));
  }

  actionsSince(family_id: string, sinceIso: string) {
    const since = Date.parse(sinceIso);
    if (Number.isNaN(since)) return fail(`actionsSince: not a timestamp: ${sinceIso}`);
    const rows = this.actionsOf(family_id).filter((a) => Date.parse(a.server_ts) >= since);
    return Promise.resolve(rows.map((a) => copy(toActionRow(a))));
  }

  createMember(i: { family_id: string; display_name: string; member_token_hash: string; fcm_token: string | null }) {
    if (!this.hasFamily(i.family_id)) return fail("members.family_id: no such family");
    if (this.members.some((m) => m.member_token_hash === i.member_token_hash)) {
      return fail("duplicate member_token_hash");
    }
    const id = crypto.randomUUID();
    const { family_id, display_name, member_token_hash, fcm_token } = i;
    this.members.push({ id, family_id, display_name, member_token_hash, fcm_token });
    return Promise.resolve({ id });
  }

  memberByTokenHash(hash: string) {
    const m = this.members.find((m) => m.member_token_hash === hash);
    return Promise.resolve(m ? { id: m.id, family_id: m.family_id } : null);
  }

  updateMemberFcmToken(id: string, fcm_token: string | null) {
    const m = this.members.find((m) => m.id === id);
    if (m) m.fcm_token = fcm_token;
    return Promise.resolve();
  }

  membersOf(family_id: string): Promise<MemberSummary[]> {
    return Promise.resolve(
      this.members
        .filter((m) => m.family_id === family_id)
        .map((m) => ({ id: m.id, display_name: m.display_name, fcm_token: m.fcm_token })),
    );
  }

  private hasFamily(id: string): boolean {
    return this.families.some((f) => f.id === id);
  }

  private findFamily(match: (f: Family) => boolean): Promise<Family | null> {
    const f = this.families.find(match);
    return Promise.resolve(f ? copy(f) : null);
  }

  /** The family's rows, ascending by seq. */
  private actionsOf(family_id: string): StoredAction[] {
    return this.actions.filter((a) => a.family_id === family_id).sort((a, b) => a.seq - b.seq);
  }
}

function copy<T>(value: T): T {
  return structuredClone(value);
}

/** A rejected promise, like a database constraint violation. */
function fail(message: string): Promise<never> {
  return Promise.reject(new Error(`MemoryRepo: ${message}`));
}
