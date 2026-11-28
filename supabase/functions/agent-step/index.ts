// Entry point for `supabase functions deploy agent-step`. Everything else is in handler.ts, which
// tests call directly with fake deps.
import { depsFromEnv } from "../_shared/deps.ts";
import { handle } from "./handler.ts";

Deno.serve((req) => handle(req, depsFromEnv()));
