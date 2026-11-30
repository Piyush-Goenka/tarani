// Storage for the Edge Functions (plan > Backend shapes, Database). Handlers depend only on Repo:
// SupabaseRepo (repo_supabase.ts) talks to Postgres with the service role key, and MemoryRepo
// (repo_memory.ts) keeps everything in memory for tests with the same constraints.
import type { ActionRow, Lang } from "./contracts/types.ts";

export interface Family {
  id: string;
  parent_name: string;
  home_language: Lang;
  pair_code: string;
  view_key: string;
  spending_cap_inr: number;
}

/** An actions row as stored: the contract row plus the family and the device that logged it. */
export type StoredAction = ActionRow & { family_id: string; device_id: string | null };

/** A family member's phone, as the alerter and the digest need it. */
export interface MemberSummary {
  id: string;
  display_name: string;
  fcm_token: string | null;
}

export interface Repo {
  /** Rejects when pair_code or view_key is taken (both are unique). */
  createFamily(i: { parent_name: string; home_language: Lang; pair_code: string; view_key: string }): Promise<{ id: string }>;
  /** Rejects when token_hash is taken or the family does not exist. */
  createDevice(i: { family_id: string; token_hash: string; name: string }): Promise<{ id: string }>;
  deviceByTokenHash(hash: string): Promise<{ id: string; family_id: string } | null>;
  /** Records a request from the device; family-feed reports the latest one as last_seen. */
  touchDevice(id: string, atIso: string): Promise<void>;
  /** The latest touchDevice time across the family's devices, or null. */
  lastSeen(family_id: string): Promise<string | null>;
  familyById(id: string): Promise<Family | null>;
  familyByViewKey(key: string): Promise<Family | null>;
  /** Exact match: callers normalize the code (upper case, no spaces or dashes) first. */
  familyByPairCode(code: string): Promise<Family | null>;
  allFamilies(): Promise<Family[]>;
  /** The row with the highest seq, or null when the family has no actions yet. */
  lastAction(family_id: string): Promise<{ seq: number; hash: string } | null>;
  actionByEventId(family_id: string, event_id: string): Promise<ActionRow | null>;
  /** "conflict" when the family already has this seq or this event_id; nothing is stored then. */
  insertAction(row: ActionRow & { family_id: string; device_id: string | null }): Promise<"ok" | "conflict">;
  /** Rows with seq > after_seq, ascending, at most `limit`. Contract rows: no family_id or device_id. */
  listActions(family_id: string, after_seq: number, limit: number): Promise<ActionRow[]>;
  /** Rows whose server_ts is at or after sinceIso, ascending by seq. */
  actionsSince(family_id: string, sinceIso: string): Promise<ActionRow[]>;
  /** Rejects when member_token_hash is taken or the family does not exist. */
  createMember(
    i: { family_id: string; display_name: string; member_token_hash: string; fcm_token: string | null },
  ): Promise<{ id: string }>;
  memberByTokenHash(hash: string): Promise<{ id: string; family_id: string } | null>;
  /** Sets (or, with null, clears) the member's FCM token. An unknown id changes nothing. */
  updateMemberFcmToken(id: string, fcm_token: string | null): Promise<void>;
  /** The family's members in the order they joined. */
  membersOf(family_id: string): Promise<MemberSummary[]>;
}

/** The ActionRow fields of a stored row, in contract order, without family_id or device_id. */
export function toActionRow(r: ActionRow): ActionRow {
  return {
    event_id: r.event_id,
    task_id: r.task_id,
    kind: r.kind,
    risk: r.risk,
    summary_en: r.summary_en,
    summary_parent: r.summary_parent,
    parent_language: r.parent_language,
    payload: r.payload,
    client_ts: r.client_ts,
    seq: r.seq,
    server_ts: r.server_ts,
    prev_hash: r.prev_hash,
    hash: r.hash,
  };
}
