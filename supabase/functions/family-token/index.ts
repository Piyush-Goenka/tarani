// POST /family-token with x-member-token (plan > Contracts v1): a joined family phone sends its new
// Firebase token after Firebase rotates it. The logic lives in handler.ts, so tests call it without
// a server.
import { depsFromEnv } from "../_shared/deps.ts";
import { handle } from "./handler.ts";

Deno.serve((req) => handle(req, depsFromEnv()));
