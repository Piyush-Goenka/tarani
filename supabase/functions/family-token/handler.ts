// POST /family-token with x-member-token (plan > Contracts v1): a joined family phone sends its new
// Firebase token after Firebase rotates it, so alerts keep reaching that phone.
import type { FamilyTokenResponse } from "../_shared/contracts/types.ts";
import type { Deps } from "../_shared/deps.ts";
import { errorResponse, HttpError, json, readJson } from "../_shared/http.ts";
import { sha256Hex } from "../_shared/ids.ts";
import type { Repo } from "../_shared/repo.ts";

export async function handle(req: Request, deps: Deps): Promise<Response> {
  try {
    const member = await requireMember(req, deps.repo);
    const body = await readJson(req, "family-token", "request");
    await deps.repo.updateMemberFcmToken(member.id, body.fcm_token);
    return json(200, { ok: true } satisfies FamilyTokenResponse);
  } catch (err) {
    return errorResponse(err);
  }
}

/**
 * The family member, from the x-member-token header that /family-join handed out. Only the token's
 * sha256Hex is stored (members.member_token_hash), so that is what is looked up. Throws HttpError
 * 401 unauthorized when the header is missing or matches no member.
 */
async function requireMember(req: Request, repo: Repo): Promise<{ id: string; family_id: string }> {
  const token = req.headers.get("x-member-token")?.trim();
  if (!token) throw new HttpError(401, "unauthorized", "missing x-member-token header");
  const member = await repo.memberByTokenHash(await sha256Hex(token));
  if (!member) throw new HttpError(401, "unauthorized", "unknown member token");
  return member;
}
