// Request authentication. The platform's JWT check is off for every function (config.toml):
// each endpoint checks its own header instead (plan > Contracts v1 > Endpoints).
import type { Env } from "./env.ts";
import { HttpError } from "./http.ts";
import { sha256Hex } from "./ids.ts";
import type { Repo } from "./repo.ts";

/**
 * The parent's phone, from the x-device-token header. Only the token's sha256Hex is stored
 * (devices.token_hash), so that is what is looked up. Throws HttpError 401 unauthorized when
 * the header is missing or matches no device.
 */
export async function requireDevice(req: Request, repo: Repo): Promise<{ deviceId: string; familyId: string }> {
  const token = req.headers.get("x-device-token")?.trim();
  if (!token) throw new HttpError(401, "unauthorized", "missing x-device-token header");
  const device = await repo.deviceByTokenHash(await sha256Hex(token));
  if (!device) throw new HttpError(401, "unauthorized", "unknown device token");
  return { deviceId: device.id, familyId: device.family_id };
}

/**
 * Checks the x-app-key header against APP_KEY, for /pair and /family-join. The app key only
 * keeps casual callers out (it ships in the APK), but it is still compared in constant time.
 * Throws HttpError 401 on a missing or wrong key, and 500 when APP_KEY is not configured, so a
 * missing secret never opens the endpoint.
 */
export function requireAppKey(req: Request, env: Env): void {
  const expected = env("APP_KEY");
  if (!expected) throw new HttpError(500, "internal", "APP_KEY is not configured on the server");
  const given = req.headers.get("x-app-key")?.trim() ?? "";
  if (!sameText(given, expected)) throw new HttpError(401, "unauthorized", "missing or wrong x-app-key header");
}

/** String equality whose running time does not depend on where the strings differ. */
function sameText(a: string, b: string): boolean {
  const x = new TextEncoder().encode(a);
  const y = new TextEncoder().encode(b);
  let diff = x.length ^ y.length;
  for (let i = 0; i < y.length; i++) diff |= (x[i] ?? 0) ^ y[i];
  return diff === 0;
}
