// POST /pair with x-app-key (plan > Contracts v1 > Endpoints): during setup the parent's phone
// creates its family and its own device. The answer carries:
// - device_token, which the phone sends as x-device-token from then on. Only its sha256Hex is
//   stored (devices.token_hash), so the token cannot be shown again.
// - pair_code and join_link, with which family phones join (family-join, CH-35).
// - dashboard_url: the family's log on the dashboard, opened with the family's view key.
import { requireAppKey } from "../_shared/auth.ts";
import { JOIN_LINK_PREFIX, type PairResponse } from "../_shared/contracts/types.ts";
import type { Deps } from "../_shared/deps.ts";
import { errorResponse, HttpError, json, readJson } from "../_shared/http.ts";
import { newPairCode, newToken, sha256Hex } from "../_shared/ids.ts";

/** Codes drawn before giving up. There are 30^6 (729 million), so even a second draw is rare. */
const PAIR_CODE_TRIES = 10;

export async function handle(req: Request, deps: Deps): Promise<Response> {
  try {
    requireAppKey(req, deps.env);
    const body = await readJson(req, "pair", "request");
    const dashboardBase = dashboardBaseUrl(deps);
    const pair_code = await freePairCode(deps);
    const view_key = newToken(16);
    const device_token = newToken(32);
    const family = await deps.repo.createFamily({
      parent_name: body.parent_name,
      home_language: body.home_language,
      pair_code,
      view_key,
    });
    const device = await deps.repo.createDevice({
      family_id: family.id,
      token_hash: await sha256Hex(device_token),
      name: body.device_name,
    });
    return json(200, {
      family_id: family.id,
      device_id: device.id,
      device_token,
      pair_code,
      join_link: `${JOIN_LINK_PREFIX}${pair_code}`,
      dashboard_url: `${dashboardBase}/?key=${view_key}`,
    } satisfies PairResponse);
  } catch (err) {
    return errorResponse(err);
  }
}

/**
 * DASHBOARD_BASE_URL without a trailing slash. When it is unset the request fails before anything
 * is stored, so no family is created with a dashboard link that leads nowhere.
 */
function dashboardBaseUrl(deps: Deps): string {
  const base = deps.env("DASHBOARD_BASE_URL")?.replace(/\/+$/, "");
  if (!base) throw new HttpError(500, "internal", "DASHBOARD_BASE_URL is not configured on the server");
  return base;
}

/** A pair code no family holds yet: a fresh code is drawn while familyByPairCode finds one taken. */
async function freePairCode(deps: Deps): Promise<string> {
  for (let i = 0; i < PAIR_CODE_TRIES; i++) {
    const code = newPairCode();
    if (!(await deps.repo.familyByPairCode(code))) return code;
  }
  throw new Error(`pair: every one of ${PAIR_CODE_TRIES} pair codes drawn was taken`);
}
