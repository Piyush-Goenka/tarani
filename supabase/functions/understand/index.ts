// POST /understand (plan > Contracts v1 > Endpoints): what the parent said becomes an intent, typed
// slots and one sentence in their language. The logic lives in handler.ts.
import { depsFromEnv } from "../_shared/deps.ts";
import { handle } from "./handler.ts";

Deno.serve((req) => handle(req, depsFromEnv()));
