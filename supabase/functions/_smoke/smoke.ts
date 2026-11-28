// Co-helper backend smoke test (CH-38): calls every deployed Edge Function with the contract
// fixtures, validates each reply against its contract schema, checks the hash chain, and prints one
// PASS, FAIL or SKIP line per check with its latency. Run it from the repo root after deploy.sh:
//
//   deno run --allow-net --allow-env --allow-read --config supabase/functions/deno.json \
//     supabase/functions/_smoke/smoke.ts --base https://<ref>.supabase.co/functions/v1
//
//   --wav <file>   also checks /stt with a 16 kHz WAV clip, and prints the detected language
//   --with-push    also logs one high-risk event, so joined family phones get a real push alert;
//                  it shows the pair code and waits while you join a family phone with it
//
// APP_KEY comes from the environment, or else from supabase/.env. A function the gateway does not
// know (404) is reported as SKIP, and so is every check that needs it. Tokens are cut to their first
// 4 characters in the output. The exit code is 1 when any check fails, 2 for a usage error.
//
// Smoke data stays in the database: every run pairs one throwaway family (parent "Asha", device
// "Co-helper smoke test") and logs a few events labelled "Smoke test", and the actions table is
// append-only, so they are never deleted.
//
// The checks themselves live in checks.ts; this file only reads the arguments and files and prints.
import { exitCode, formatReport, isWav, loadFixtures, parseEnvFile, runSmoke } from "./checks.ts";

/** Everything main touches outside itself, so smoke_test.ts can run it without files or network. */
export interface SmokeIo {
  args: string[];
  /** The process environment. */
  env(name: string): string | undefined;
  /** The text of supabase/.env, or null when it does not exist. */
  envFile(): string | null;
  /** contracts/fixtures/<name>.json, parsed. */
  fixture(name: string): unknown;
  /** The --wav clip. */
  readFile(path: string): Uint8Array;
  fetchFn: typeof fetch;
  print(line: string): void;
  /** Shows a message and waits for Enter; null when there is no terminal to answer. */
  prompt(message: string): string | null;
}

export const USAGE = [
  "Usage, from the repo root:",
  "  deno run --allow-net --allow-env --allow-read --config supabase/functions/deno.json \\",
  "    supabase/functions/_smoke/smoke.ts --base https://<ref>.supabase.co/functions/v1 [--wav clip.wav] [--with-push]",
  "",
  "  --base URL    the deployed functions: https://<ref>.supabase.co/functions/v1",
  "  --wav FILE    also check /stt with this 16 kHz WAV clip (at most 1.5 MB)",
  "  --with-push   also log one high-risk event; it waits while you join a family phone with the pair code",
  "APP_KEY comes from the environment, or else from supabase/.env.",
].join("\n");

/** The 1.5 MB that /stt accepts (LIMITS.sttAudioMaxBytes). */
const MAX_WAV_BYTES = 1_500_000;

export interface SmokeArgs {
  base: string;
  wav: string | null;
  withPush: boolean;
  help: boolean;
}

/** Reads --base URL, --wav FILE, --with-push and --help (also as --flag=value). */
export function parseSmokeArgs(args: string[]): SmokeArgs | { error: string } {
  const out: SmokeArgs = { base: "", wav: null, withPush: false, help: false };
  for (let i = 0; i < args.length; i++) {
    const arg = args[i];
    const eq = arg.startsWith("--") ? arg.indexOf("=") : -1;
    const flag = eq === -1 ? arg : arg.slice(0, eq);
    const inline = eq === -1 ? undefined : arg.slice(eq + 1);
    const value = () => inline ?? args[++i] ?? "";
    switch (flag) {
      case "--base":
        out.base = value();
        break;
      case "--wav":
        out.wav = value();
        if (!out.wav) return { error: "--wav needs a file" };
        break;
      case "--with-push":
      case "--help":
      case "-h":
        if (inline !== undefined) return { error: `${flag} takes no value` };
        if (flag === "--with-push") out.withPush = true;
        else out.help = true;
        break;
      default:
        return { error: `unknown argument: ${arg}` };
    }
  }
  if (out.help) return out;
  if (!out.base) return { error: "--base is required, such as --base https://<ref>.supabase.co/functions/v1" };
  let url: URL;
  try {
    url = new URL(out.base);
  } catch {
    return { error: `--base is not a URL: ${out.base}` };
  }
  if (url.protocol !== "https:" && url.protocol !== "http:") return { error: "--base must be an https:// URL" };
  return { ...out, base: out.base.replace(/\/+$/, "") };
}

/** Runs the smoke test and returns the exit code: 0 all passed or skipped, 1 a check failed, 2 usage. */
export async function main(io: SmokeIo): Promise<number> {
  const args = parseSmokeArgs(io.args);
  if ("error" in args) {
    io.print(`smoke: ${args.error}`);
    io.print(USAGE);
    return 2;
  }
  if (args.help) {
    io.print(USAGE);
    return 0;
  }

  const envText = io.envFile();
  const appKey = io.env("APP_KEY")?.trim() || (envText === null ? "" : parseEnvFile(envText).values.get("APP_KEY")?.trim() ?? "");
  if (!appKey) {
    io.print("smoke: APP_KEY is not set: export APP_KEY=<the value in supabase/.env>, or fill it in supabase/.env");
    return 2;
  }

  let wav: Uint8Array | null = null;
  if (args.wav) {
    try {
      wav = io.readFile(args.wav);
    } catch (e) {
      io.print(`smoke: cannot read --wav ${args.wav}: ${e instanceof Error ? e.message : String(e)}`);
      return 2;
    }
    const problem = wav.length > MAX_WAV_BYTES
      ? "is larger than 1.5 MB, the most /stt accepts"
      : isWav(wav)
      ? null
      : "is not a WAV file (no RIFF/WAVE header)";
    if (problem) {
      io.print(`smoke: --wav ${args.wav} ${problem}`);
      return 2;
    }
  }

  io.print(`Co-helper smoke test against ${args.base}`);
  io.print("This run pairs one throwaway family; its events stay in the database (actions is append-only).");
  const results = await runSmoke({
    base: args.base,
    appKey,
    fixtures: loadFixtures((name) => io.fixture(name)),
    fetchFn: io.fetchFn,
    wav,
    withPush: args.withPush,
    beforePush: (pairCode) => {
      io.prompt(
        `Push alert check: join a family phone to this throwaway family with pair code ${pairCode} (family mode > Join), then press Enter.`,
      );
    },
  });
  io.print(formatReport(results));
  if (!results.some((r) => r.status === "PASS")) {
    io.print("Nothing passed: check that --base is https://<ref>.supabase.co/functions/v1 and that supabase/deploy.sh ran.");
  }
  return exitCode(results);
}

const ENV_FILE = new URL("../../.env", import.meta.url);
const FIXTURES = new URL("../../../contracts/fixtures/", import.meta.url);

/** The real files, environment, network and terminal. */
export function realIo(): SmokeIo {
  return {
    args: Deno.args,
    env: (name) => Deno.env.get(name),
    envFile: () => {
      try {
        return Deno.readTextFileSync(ENV_FILE);
      } catch (e) {
        if (e instanceof Deno.errors.NotFound) return null;
        throw e;
      }
    },
    fixture: (name) => JSON.parse(Deno.readTextFileSync(new URL(`${name}.json`, FIXTURES))),
    readFile: (path) => Deno.readFileSync(path),
    fetchFn: (input, init) => fetch(input, init),
    print: (line) => console.log(line),
    prompt: (message) => prompt(message),
  };
}

if (import.meta.main) Deno.exit(await main(realIo()));
