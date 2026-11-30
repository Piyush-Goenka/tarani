// POST /stt, the Supabase Edge Function entry point. The logic lives in handler.ts, which the
// tests call directly with fake deps.
import { depsFromEnv } from "../_shared/deps.ts";
import { handle } from "./handler.ts";

Deno.serve((req) => handle(req, depsFromEnv()));
