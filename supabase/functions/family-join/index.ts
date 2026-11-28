// POST /family-join with x-app-key (plan > Contracts v1): a family phone joins with the parent's
// pair code. The logic lives in handler.ts, so tests call it without a server.
import { depsFromEnv } from "../_shared/deps.ts";
import { handle } from "./handler.ts";

Deno.serve((req) => handle(req, depsFromEnv()));
