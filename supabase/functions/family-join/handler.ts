// POST /family-join with x-app-key (plan > Contracts v1): a family member's phone joins the family
// with the 6-character pair code from the parent's setup screen. The member token in the response
// reaches this phone once; only its sha256Hex is stored (members.member_token_hash).
import { dashboardUrl } from "../_shared/alerter_push.ts";
import { requireAppKey } from "../_shared/auth.ts";
import type { FamilyJoinResponse } from "../_shared/contracts/types.ts";
import type { Deps } from "../_shared/deps.ts";
import { errorResponse, HttpError, json, readJson } from "../_shared/http.ts";
import { newToken, sha256Hex } from "../_shared/ids.ts";

export async function handle(req: Request, deps: Deps): Promise<Response> {
  try {
    requireAppKey(req, deps.env);
    const body = await readJson(req, "family-join", "request");
    const displayName = body.display_name.trim();
    if (displayName === "") throw new HttpError(400, "bad_request", "/display_name must not be blank");
    const family = await deps.repo.familyByPairCode(normalizePairCode(body.pair_code));
    if (!family) throw new HttpError(404, "not_found", "no family has this pair code");
    const memberToken = newToken(32);
    const member = await deps.repo.createMember({
      family_id: family.id,
      display_name: displayName,
      member_token_hash: await sha256Hex(memberToken),
      fcm_token: body.fcm_token,
    });
    return json(
      200,
      {
        member_id: member.id,
        member_token: memberToken,
        family: { id: family.id, parent_name: family.parent_name, home_language: family.home_language },
        dashboard_url: dashboardUrl(deps.env("DASHBOARD_BASE_URL"), family.view_key),
      } satisfies FamilyJoinResponse,
    );
  } catch (err) {
    return errorResponse(err);
  }
}

/** The code as stored: upper case, without the spaces and dashes people type (the schema allows them). */
function normalizePairCode(code: string): string {
  return code.toUpperCase().replace(/[\s-]+/g, "");
}
