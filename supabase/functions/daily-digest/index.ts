import { depsFromEnv } from "../_shared/deps.ts";
import { requireEnv } from "../_shared/env.ts";
import { FcmSender } from "../_shared/fcm.ts";
import { type DigestDeps, handle } from "./handler.ts";

const production = depsFromEnv();
let sender: FcmSender | undefined;

const deps: DigestDeps = {
  get repo() {
    return production.repo;
  },
  get sender() {
    return sender ??= new FcmSender(
      requireEnv("FCM_PROJECT_ID", production.env),
      requireEnv("FCM_SERVICE_ACCOUNT_JSON", production.env),
      production.fetchFn,
      production.now,
    );
  },
  now: production.now,
  env: production.env,
};

Deno.serve((req) => handle(req, deps));
