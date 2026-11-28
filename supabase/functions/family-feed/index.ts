// Entry point for `supabase functions deploy family-feed`: the handler with the production deps.
// Tests call handler.ts directly.
import { depsFromEnv } from "../_shared/deps.ts";
import { handle } from "./handler.ts";

Deno.serve((req) => handle(req, depsFromEnv()));
