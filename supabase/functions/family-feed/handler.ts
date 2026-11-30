// GET /family-feed?key=<view_key>&after_seq=<int> (plan > Contracts v1 > Endpoints): the family's
// log for the web dashboard (CH-40) and the family app (CH-26), which poll it every 2 s.
// - The view key is the only secret: whoever holds the dashboard link can read the log.
// - The dashboard is a static page on another origin, so every answer carries permissive CORS
//   headers, errors included (without them the browser hides the status, and an unknown key
//   would look like a network failure), and OPTIONS preflights are answered.
// - Cache-Control: no-store, so every poll reads the log afresh.
import { type FamilyFeedResponse, LIMITS } from "../_shared/contracts/types.ts";
import type { Deps } from "../_shared/deps.ts";
import { errorResponse, HttpError, json } from "../_shared/http.ts";

/** Set on every family-feed answer, preflights and errors included. */
const FEED_HEADERS: Readonly<Record<string, string>> = {
  "cache-control": "no-store",
  "access-control-allow-origin": "*",
  "access-control-allow-methods": "GET, OPTIONS",
  "access-control-allow-headers": "authorization, x-client-info, apikey, content-type",
};

/** actions.seq is a Postgres int, so no row has a larger seq, and a larger after_seq would fail the query. */
const MAX_SEQ = 2147483647;

export async function handle(req: Request, deps: Deps): Promise<Response> {
  const res = req.method === "OPTIONS" ? new Response(null, { status: 204 }) : await feedOrError(req, deps);
  for (const [name, value] of Object.entries(FEED_HEADERS)) res.headers.set(name, value);
  return res;
}

async function feedOrError(req: Request, deps: Deps): Promise<Response> {
  try {
    return await feed(req, deps);
  } catch (err) {
    return errorResponse(err);
  }
}

async function feed(req: Request, deps: Deps): Promise<Response> {
  if (req.method !== "GET") throw new HttpError(405, "bad_request", "family-feed answers GET only");
  const params = new URL(req.url).searchParams;
  const key = params.get("key")?.trim();
  if (!key) throw new HttpError(400, "bad_request", "missing key: the view key from the dashboard link");
  const afterSeq = afterSeqParam(params.get("after_seq"));
  const family = await deps.repo.familyByViewKey(key);
  if (!family) throw new HttpError(404, "not_found", "unknown view key");
  const [events, last_seen] = await Promise.all([
    deps.repo.listActions(family.id, afterSeq, LIMITS.feedMaxEvents),
    deps.repo.lastSeen(family.id),
  ]);
  return json(200, {
    family: { id: family.id, parent_name: family.parent_name, home_language: family.home_language },
    events,
    last_seen,
  } satisfies FamilyFeedResponse);
}

/** after_seq: a whole number from 0 to MAX_SEQ. Absent or empty means 0, the whole log. */
function afterSeqParam(raw: string | null): number {
  if (raw === null || raw === "") return 0;
  if (/^\d+$/.test(raw) && Number(raw) <= MAX_SEQ) return Number(raw);
  throw new HttpError(400, "bad_request", `after_seq must be a whole number from 0 to ${MAX_SEQ}`);
}
