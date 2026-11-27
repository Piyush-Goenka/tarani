// Everything a handler needs from the outside world (plan > Backend shapes). Handlers are pure
// functions of (Request, Deps): tests pass MemoryRepo and fakes, and each index.ts passes the
// production deps:
//
//   Deno.serve((req) => handle(req, depsFromEnv()));
//
// Later cards replace the *FromEnv factories in llm.ts, stt.ts, tts.ts and alerter.ts, never
// this file.
import { type Alerter, alerterFromEnv } from "./alerter.ts";
import { env } from "./env.ts";
import { type Llm, llmFromEnv } from "./llm.ts";
import type { Repo } from "./repo.ts";
import { supabaseRepoFromEnv } from "./repo_supabase.ts";
import { type Stt, sttFromEnv } from "./stt.ts";
import { type Tts, ttsFromEnv } from "./tts.ts";

export interface Deps {
  repo: Repo;
  llm: Llm;
  stt: Stt;
  tts: Tts;
  alerter: Alerter;
  now: () => Date;
  fetchFn: typeof fetch;
  env: (name: string) => string | undefined;
}

let production: Deps | undefined;

/**
 * The production deps, built once per isolate so clients and caches (such as the FCM access
 * token) live across requests. Each dependency is created on first use: a misconfigured provider
 * fails only the requests that need it, and inside the handler, so they still get a JSON error.
 * Pass the object as it is; spreading it ({ ...deps }) would create every dependency at once.
 */
export function depsFromEnv(): Deps {
  if (production) return production;
  const repo = once(() => supabaseRepoFromEnv(env));
  const llm = once(() => llmFromEnv(env));
  const stt = once(() => sttFromEnv(env));
  const tts = once(() => ttsFromEnv(env));
  const alerter = once(() => alerterFromEnv(repo(), env));
  production = {
    get repo() {
      return repo();
    },
    get llm() {
      return llm();
    },
    get stt() {
      return stt();
    },
    get tts() {
      return tts();
    },
    get alerter() {
      return alerter();
    },
    now: () => new Date(),
    fetchFn: (input, init) => fetch(input, init),
    env,
  };
  return production;
}

/** make(), called on first use and then remembered. A throw is not remembered: the next use retries. */
function once<T>(make: () => T): () => T {
  let made: { value: T } | undefined;
  return () => (made ??= { value: make() }).value;
}
