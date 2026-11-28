import { createHash, timingSafeEqual } from "node:crypto";
import type { PushSender } from "../_shared/alerter.ts";
import type { DailyDigestResponse } from "../_shared/contracts/types.ts";
import type { Env } from "../_shared/env.ts";
import { errorResponse, HttpError, json, readJson } from "../_shared/http.ts";
import type { Repo } from "../_shared/repo.ts";
import { buildDigest } from "./digest.ts";

const DAY_MS = 24 * 60 * 60 * 1000;

export interface DigestDeps {
  repo: Pick<Repo, "allFamilies" | "actionsSince" | "membersOf">;
  sender: PushSender;
  now: () => Date;
  env: Env;
}

export async function handle(
  req: Request,
  deps: DigestDeps,
): Promise<Response> {
  try {
    if (req.method !== "POST") {
      throw new HttpError(405, "bad_request", "daily-digest accepts POST only");
    }
    const expected = deps.env("CRON_SECRET")?.trim();
    const given = req.headers.get("x-cron-secret")?.trim();
    if (!expected || !given || !timingSafeEqual(hash(given), hash(expected))) {
      throw new HttpError(
        401,
        "unauthorized",
        "missing or invalid cron secret",
      );
    }
    await readJson(req, "daily-digest", "request");

    const since = new Date(deps.now().getTime() - DAY_MS).toISOString();
    const dashboardBase = deps.env("DASHBOARD_BASE_URL") ?? "";
    const { repo } = deps;
    let sent = 0;
    for (const family of await repo.allFamilies()) {
      const rows = await repo.actionsSince(family.id, since);
      const message = buildDigest(family, rows, dashboardBase);
      if (!message) continue;
      const members = await repo.membersOf(family.id);
      // A phone can appear in multiple member records if it joins the same family twice.
      const tokens = [...new Set(members.map(({ fcm_token }) => fcm_token))]
        .filter((token): token is string => !!token);
      const results = await Promise.all(
        tokens.map((token) => deps.sender.send(token, message)),
      );
      sent += results.filter((result) => result === "ok").length;
    }
    return json(200, { sent } satisfies DailyDigestResponse);
  } catch (err) {
    return errorResponse(err);
  }
}

function hash(secret: string): Uint8Array {
  return createHash("sha256").update(secret).digest();
}
