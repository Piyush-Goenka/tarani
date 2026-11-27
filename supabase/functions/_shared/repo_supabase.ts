// Repo on Supabase Postgres, through supabase-js with the service role key. That key bypasses
// row level security; every table has RLS on and no policies, so no other key can read them.
// No test covers this file (it needs a live database); MemoryRepo mirrors its behaviour.
import { createClient, type PostgrestError, type SupabaseClient } from "@supabase/supabase-js";
import type { ActionRow, Lang } from "./contracts/types.ts";
import { env as defaultEnv, type Env, requireEnv } from "./env.ts";
import { type Family, type MemberSummary, type Repo, toActionRow } from "./repo.ts";

const FAMILY_COLUMNS = "id, parent_name, home_language, pair_code, view_key, spending_cap_inr";
const ACTION_COLUMNS =
  "event_id, task_id, kind, risk, summary_en, summary_parent, parent_language, payload, client_ts, seq, server_ts, prev_hash, hash";
/** Postgres unique_violation: a duplicate (family_id, seq) or (family_id, event_id). */
const UNIQUE_VIOLATION = "23505";

export class SupabaseRepo implements Repo {
  #client: SupabaseClient | undefined;

  /** `connect` runs on the first query, so building the deps never needs the environment. */
  constructor(private readonly connect: () => SupabaseClient) {}

  private get db(): SupabaseClient {
    return (this.#client ??= this.connect());
  }

  async createFamily(i: { parent_name: string; home_language: Lang; pair_code: string; view_key: string }) {
    const { data, error } = await this.db
      .from("families")
      .insert({ parent_name: i.parent_name, home_language: i.home_language, pair_code: i.pair_code, view_key: i.view_key })
      .select("id")
      .single();
    return { id: must<{ id: string }>("createFamily", data, error).id };
  }

  async createDevice(i: { family_id: string; token_hash: string; name: string }) {
    const { data, error } = await this.db
      .from("devices")
      .insert({ family_id: i.family_id, token_hash: i.token_hash, name: i.name })
      .select("id")
      .single();
    return { id: must<{ id: string }>("createDevice", data, error).id };
  }

  async deviceByTokenHash(hash: string) {
    const { data, error } = await this.db.from("devices").select("id, family_id").eq("token_hash", hash).maybeSingle();
    return maybe<{ id: string; family_id: string }>("deviceByTokenHash", data, error);
  }

  async touchDevice(id: string, atIso: string) {
    const { error } = await this.db.from("devices").update({ last_seen_at: atIso }).eq("id", id);
    check("touchDevice", error);
  }

  async lastSeen(family_id: string) {
    const { data, error } = await this.db
      .from("devices")
      .select("last_seen_at")
      .eq("family_id", family_id)
      .not("last_seen_at", "is", null)
      .order("last_seen_at", { ascending: false })
      .limit(1)
      .maybeSingle();
    const at = maybe<{ last_seen_at: string }>("lastSeen", data, error)?.last_seen_at;
    return at ? toIsoUtc(at) : null;
  }

  familyById(id: string) {
    return this.family("familyById", "id", id);
  }

  familyByViewKey(key: string) {
    return this.family("familyByViewKey", "view_key", key);
  }

  familyByPairCode(code: string) {
    return this.family("familyByPairCode", "pair_code", code);
  }

  /** At most the API's max_rows (1000 by default), plenty for the hackathon. */
  async allFamilies() {
    const { data, error } = await this.db.from("families").select(FAMILY_COLUMNS).order("created_at");
    check("allFamilies", error);
    return (data ?? []) as Family[];
  }

  async lastAction(family_id: string) {
    const { data, error } = await this.db
      .from("actions")
      .select("seq, hash")
      .eq("family_id", family_id)
      .order("seq", { ascending: false })
      .limit(1)
      .maybeSingle();
    return maybe<{ seq: number; hash: string }>("lastAction", data, error);
  }

  async actionByEventId(family_id: string, event_id: string) {
    const { data, error } = await this.db
      .from("actions")
      .select(ACTION_COLUMNS)
      .eq("family_id", family_id)
      .eq("event_id", event_id)
      .maybeSingle();
    const row = maybe<ActionRow>("actionByEventId", data, error);
    return row ? toActionRow(row) : null;
  }

  /** A plain INSERT: the append-only trigger also refuses upserts, which run as UPDATEs. */
  async insertAction(row: ActionRow & { family_id: string; device_id: string | null }): Promise<"ok" | "conflict"> {
    const { error } = await this.db
      .from("actions")
      .insert({ ...toActionRow(row), family_id: row.family_id, device_id: row.device_id });
    if (error?.code === UNIQUE_VIOLATION) return "conflict";
    check("insertAction", error);
    return "ok";
  }

  async listActions(family_id: string, after_seq: number, limit: number) {
    const { data, error } = await this.db
      .from("actions")
      .select(ACTION_COLUMNS)
      .eq("family_id", family_id)
      .gt("seq", after_seq)
      .order("seq")
      .limit(limit);
    check("listActions", error);
    return ((data ?? []) as ActionRow[]).map(toActionRow);
  }

  /**
   * server_ts is text that log-action always writes with Date.toISOString() (UTC, milliseconds),
   * so comparing it with sinceIso in that same format orders by time. At most max_rows rows.
   */
  async actionsSince(family_id: string, sinceIso: string) {
    const since = new Date(sinceIso);
    if (Number.isNaN(since.getTime())) throw new Error(`actionsSince: not a timestamp: ${sinceIso}`);
    const { data, error } = await this.db
      .from("actions")
      .select(ACTION_COLUMNS)
      .eq("family_id", family_id)
      .gte("server_ts", since.toISOString())
      .order("seq");
    check("actionsSince", error);
    return ((data ?? []) as ActionRow[]).map(toActionRow);
  }

  async createMember(
    i: { family_id: string; display_name: string; member_token_hash: string; fcm_token: string | null },
  ) {
    const { data, error } = await this.db
      .from("members")
      .insert({
        family_id: i.family_id,
        display_name: i.display_name,
        member_token_hash: i.member_token_hash,
        fcm_token: i.fcm_token,
      })
      .select("id")
      .single();
    return { id: must<{ id: string }>("createMember", data, error).id };
  }

  async memberByTokenHash(hash: string) {
    const { data, error } = await this.db
      .from("members")
      .select("id, family_id")
      .eq("member_token_hash", hash)
      .maybeSingle();
    return maybe<{ id: string; family_id: string }>("memberByTokenHash", data, error);
  }

  async updateMemberFcmToken(id: string, fcm_token: string | null) {
    const { error } = await this.db
      .from("members")
      .update({ fcm_token, updated_at: new Date().toISOString() })
      .eq("id", id);
    check("updateMemberFcmToken", error);
  }

  async membersOf(family_id: string) {
    const { data, error } = await this.db
      .from("members")
      .select("id, display_name, fcm_token")
      .eq("family_id", family_id)
      .order("created_at");
    check("membersOf", error);
    return (data ?? []) as MemberSummary[];
  }

  private async family(op: string, column: string, value: string): Promise<Family | null> {
    const { data, error } = await this.db.from("families").select(FAMILY_COLUMNS).eq(column, value).maybeSingle();
    return maybe<Family>(op, data, error);
  }
}

/** A SupabaseRepo for SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY, read on the first query. */
export function supabaseRepoFromEnv(from: Env = defaultEnv): SupabaseRepo {
  return new SupabaseRepo(() =>
    createClient(requireEnv("SUPABASE_URL", from), requireEnv("SUPABASE_SERVICE_ROLE_KEY", from), {
      auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
    })
  );
}

function check(op: string, error: PostgrestError | null): void {
  if (error) throw new Error(`supabase ${op}: ${error.message}${error.code ? ` (${error.code})` : ""}`);
}

/** The single row a query returned, or null when it found none. */
function maybe<T>(op: string, data: unknown, error: PostgrestError | null): T | null {
  check(op, error);
  return (data ?? null) as T | null;
}

/** The single row an insert returned; throws when there is none. */
function must<T>(op: string, data: unknown, error: PostgrestError | null): T {
  const row = maybe<T>(op, data, error);
  if (row === null) throw new Error(`supabase ${op}: no row returned`);
  return row;
}

/** A timestamptz as PostgREST returns it ("2026-11-28T04:31:00.123456+00:00") as ISO UTC text. */
function toIsoUtc(at: string): string {
  const ms = Date.parse(at);
  return Number.isNaN(ms) ? at : new Date(ms).toISOString();
}
