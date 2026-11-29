#!/usr/bin/env bash
# Co-helper backend deploy (CH-38): from a filled-in supabase/.env to a working hosted backend in
# one command. It links the Supabase project, applies the migrations, sets the Edge Function
# secrets and deploys every function that exists, then prints the smoke test to run next.
#
#   supabase/deploy.sh [--dry-run] [--only stt,tts] [--skip-db] [--skip-secrets]
#
#   --dry-run       run the preflight, then print every other command instead of running it
#   --only a,b      deploy only these functions (the database and secrets steps still run)
#   --skip-db       leave out the migrations (db push)
#   --skip-secrets  leave out the secrets (secrets set)
#
# It works from any directory: the repo root is the folder above this script, and every command
# runs there. The Supabase CLI is $SUPABASE_BIN, else <repo>/.tools/bin/supabase, else `supabase`
# on PATH. The macOS /bin/bash (3.2) is enough.
#
# Preflight. Every problem is printed with what to do next, and any problem stops the script:
#   - supabase/.env exists (copy it from supabase/.env.example) and every line is NAME=value.
#   - APP_KEY, DASHBOARD_BASE_URL and the credentials for the configured model and speech providers
#     are set.
#   - Optional, with a warning when empty: FCM_PROJECT_ID and FCM_SERVICE_ACCOUNT_JSON (push
#     alerts) and CRON_SECRET (daily digest). When set, FCM_SERVICE_ACCOUNT_JSON must be the
#     service-account key's JSON on one line (parsed with python3 when it is installed).
#   - The project is linked (supabase/.temp/project-ref). If not, the script links it with
#     SUPABASE_PROJECT_REF (from the shell or supabase/.env), or stops and says how to link.
#
# Steps, each command printed before it runs:
#   1. `db push --remote` applies supabase/migrations/ to the linked project. The database password
#      comes from SUPABASE_DB_PASSWORD (shell or supabase/.env), never from a flag; without it the
#      CLI asks.
#   2. `secrets set --env-file <temporary file>`. The secrets are every NAME=value in supabase/.env
#      except empty values and SUPABASE_* names (the platform sets those and refuses them). That is
#      secretEntries in functions/_smoke/checks.ts, which smoke_test.ts tests (envFileFiltering);
#      parseEnvFile and formatEnvFile there describe how values are read and written. A trap deletes
#      the temporary file, even on failure, and no value is ever printed.
#   3. `functions deploy` for every [functions.<name>] in config.toml that has
#      functions/<name>/index.ts, in one call with --use-api (bundled server-side, no Docker),
#      --no-verify-jwt and --import-map supabase/functions/deno.json, which config.toml declares too.
#   4. The functions base URL and the smoke command to run next.
#   5. The steps that stay manual.
#
# db push, secrets set and functions deploy each ask before they change the hosted project. To
# answer yes up front, export SUPABASE_YES=1 in the shell (the CLI ignores it in .env files).
set -euo pipefail

start_dir=$PWD
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo="$(cd "$here/.." && pwd)"
cd "$repo"

env_file=supabase/.env
config=supabase/config.toml
ref_file=supabase/.temp/project-ref
import_map=supabase/functions/deno.json

usage() {
  cat << 'EOF'
Usage: supabase/deploy.sh [--dry-run] [--only stt,tts] [--skip-db] [--skip-secrets]
  --dry-run       run the preflight, then print every other command instead of running it
  --only a,b      deploy only these functions (the database and secrets steps still run)
  --skip-db       leave out the migrations (db push)
  --skip-secrets  leave out the secrets (secrets set)
EOF
}

dry_run=0
skip_db=0
skip_secrets=0
only_arg=""
only_given=0
while [ $# -gt 0 ]; do
  case $1 in
    --dry-run) dry_run=1 ;;
    --skip-db) skip_db=1 ;;
    --skip-secrets) skip_secrets=1 ;;
    --only)
      if [ $# -lt 2 ]; then
        echo "deploy.sh: --only needs a list of functions, such as --only stt,tts" >&2
        exit 2
      fi
      only_arg=$2
      only_given=1
      shift
      ;;
    --only=*) only_arg=${1#--only=}; only_given=1 ;;
    -h | --help) usage; exit 0 ;;
    *)
      echo "deploy.sh: unknown argument: $1" >&2
      usage >&2
      exit 2
      ;;
  esac
  shift
done

# ---------------------------------------------------------------------------------------------
# Helpers

problems=0
ok() { printf '  ok    %s\n' "$*"; }
warn() { printf '  warn  %s\n' "$*"; }
fix() {
  printf '  FIX   %s\n' "$*"
  problems=$((problems + 1))
}

nl=$'\n'
cr=$'\r'

# Sets REPLY to $1 without leading and trailing whitespace.
trim() {
  REPLY=$1
  REPLY=${REPLY#"${REPLY%%[![:space:]]*}"}
  REPLY=${REPLY%"${REPLY##*[![:space:]]}"}
}

# Prints the arguments as "a, b, c".
join_list() {
  local out="" item
  for item in "$@"; do out="${out:+$out, }$item"; done
  printf '%s' "$out"
}

# Whether $1 is one of the other arguments.
in_list() {
  local needle=$1 item
  shift
  for item in "$@"; do
    if [ "$item" = "$needle" ]; then return 0; fi
  done
  return 1
}

# supabase/.env as two parallel arrays (bash 3.2 has no associative arrays).
env_names=()
env_values=()

# Stores NAME VALUE; the last line for a name wins.
env_set() {
  local i=0
  while [ "$i" -lt "${#env_names[@]}" ]; do
    if [ "${env_names[$i]}" = "$1" ]; then
      env_values[$i]=$2
      warn "$1 appears more than once in $env_file: the last line wins"
      return 0
    fi
    i=$((i + 1))
  done
  env_names+=("$1")
  env_values+=("$2")
}

# Prints the value of NAME from supabase/.env as written, or nothing.
env_raw() {
  local i=0
  while [ "$i" -lt "${#env_names[@]}" ]; do
    if [ "${env_names[$i]}" = "$1" ]; then
      printf '%s' "${env_values[$i]}"
      return 0
    fi
    i=$((i + 1))
  done
  return 0
}

# Prints the value of NAME from supabase/.env without surrounding whitespace, or nothing. A blank
# value counts as empty, as it does for the functions (_shared/env.ts).
env_get() {
  trim "$(env_raw "$1")"
  printf '%s' "$REPLY"
}

provider_setting() {
  local value
  value=$(env_get "$1")
  printf '%s' "${value:-$2}" | LC_ALL=C tr '[:upper:]' '[:lower:]'
}

require_value() {
  if [ -z "$(env_get "$1")" ]; then
    fix "$1 is empty in $env_file: set it to $2"
  fi
}

# Reads supabase/.env with the rules of parseEnvFile in functions/_smoke/checks.ts: NAME=value per
# line, an optional "export ", blank lines and # comments skipped; a value in matching quotes runs
# to the closing quote (\n and \r are expanded inside "..."), and an unquoted value ends at # and
# is trimmed. A bad line is a problem that names the line and variable, never the value.
assign_re='^(export[[:space:]]+)?([A-Za-z_][A-Za-z0-9_]*)[[:space:]]*=(.*)$'
read_env_file() {
  local n=0 line name value quote inner after
  while IFS= read -r line || [ -n "$line" ]; do
    n=$((n + 1))
    trim "${line%"$cr"}"
    line=$REPLY
    case $line in '' | '#'*) continue ;; esac
    if ! [[ $line =~ $assign_re ]]; then
      fix "$env_file line $n is not NAME=value (a value must stay on one line)"
      continue
    fi
    name=${BASH_REMATCH[2]}
    trim "${BASH_REMATCH[3]}"
    value=$REPLY
    quote=${value:0:1}
    case $quote in
      "'" | '"' | '`')
        inner=${value:1}
        case $inner in
          *"$quote"*) ;;
          *)
            fix "$env_file line $n: $name opens a quote that does not close on the same line (keep the value on one line)"
            continue
            ;;
        esac
        after=${inner#*"$quote"}
        inner=${inner%%"$quote"*}
        trim "$after"
        case $REPLY in
          '' | '#'*) ;;
          *)
            fix "$env_file line $n: $name has text after its closing quote"
            continue
            ;;
        esac
        if [ "$quote" = '"' ]; then
          inner=${inner//\\n/$nl}
          inner=${inner//\\r/$cr}
        fi
        value=$inner
        ;;
      *)
        trim "${value%%"#"*}"
        value=$REPLY
        ;;
    esac
    env_set "$name" "$value"
  done < "$env_file"
}

# Checks FCM_SERVICE_ACCOUNT_JSON ($1) against FCM_PROJECT_ID ($2) without printing either value.
check_fcm_json() {
  local project status=0
  if ! command -v python3 > /dev/null 2>&1; then
    warn "python3 is not installed, so FCM_SERVICE_ACCOUNT_JSON was not parsed: make sure it is the key file's whole JSON on one line"
    return 0
  fi
  project=$(printf '%s' "$1" | python3 -c '
import json, sys
try:
    key = json.loads(sys.stdin.read())
except ValueError:
    sys.exit(3)
if not isinstance(key, dict) or key.get("type") != "service_account" or not key.get("client_email") or not key.get("private_key"):
    sys.exit(4)
print(key.get("project_id") or "")
' 2> /dev/null) || status=$?
  case $status in
    0)
      if [ -n "$2" ] && [ -n "$project" ] && [ "$project" != "$2" ]; then
        warn "FCM_SERVICE_ACCOUNT_JSON belongs to another Firebase project than FCM_PROJECT_ID: pushes fail until they match"
      else
        ok "FCM_SERVICE_ACCOUNT_JSON is a service-account key"
      fi
      ;;
    3) fix "FCM_SERVICE_ACCOUNT_JSON is not valid JSON: put the key file's whole JSON on one line, in single quotes" ;;
    4) fix "FCM_SERVICE_ACCOUNT_JSON is not a service-account key: in Firebase use Project settings > Service accounts > Generate new private key (not google-services.json)" ;;
    *) warn "FCM_SERVICE_ACCOUNT_JSON could not be checked (python3 exited with $status)" ;;
  esac
}

# The command on one line, with the CLI as the user knows it ($cli_shown).
shown() {
  local out=$cli_shown arg
  shift
  for arg in "$@"; do out="$out $(printf '%q' "$arg")"; done
  printf '%s' "$out"
}

# Prints a CLI command, then runs it (only prints it with --dry-run). A failure stops the script.
run() {
  if [ "$dry_run" = 1 ]; then
    printf '  [dry run] %s\n' "$(shown "$@")"
    return 0
  fi
  printf '  + %s\n' "$(shown "$@")"
  if ! "$@"; then
    printf '\ndeploy.sh: the command above failed. Fix what it says, then run supabase/deploy.sh again\n' >&2
    printf '(--skip-db, --skip-secrets and --only leave out the steps that already worked).\n' >&2
    exit 1
  fi
}

secrets_tmp=""
cleanup() {
  if [ -n "$secrets_tmp" ]; then rm -f "$secrets_tmp"; fi
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
trap 'exit 129' HUP

# ---------------------------------------------------------------------------------------------
# Preflight

echo "Co-helper backend deploy"
if [ "$dry_run" = 1 ]; then echo "Dry run: the preflight runs, and every other command is only printed."; fi
echo
echo "Preflight"

cli=""
cli_shown=supabase
if [ -n "${SUPABASE_BIN:-}" ]; then
  # A relative path counts from where the script was started; a bare name is looked up on PATH.
  case $SUPABASE_BIN in
    /*) bin=$SUPABASE_BIN ;;
    */*) bin="$start_dir/$SUPABASE_BIN" ;;
    *) bin=$(command -v "$SUPABASE_BIN" 2> /dev/null || true) ;;
  esac
  if [ -n "$bin" ] && [ -f "$bin" ] && [ -x "$bin" ]; then
    cli=$bin
    cli_shown=$SUPABASE_BIN
  else
    fix "SUPABASE_BIN is $SUPABASE_BIN, which is not an executable file: fix it or unset it"
  fi
elif [ -x .tools/bin/supabase ]; then
  cli="$repo/.tools/bin/supabase"
  cli_shown=.tools/bin/supabase
elif command -v supabase > /dev/null 2>&1; then
  cli=supabase
else
  fix "no Supabase CLI: put it at .tools/bin/supabase, set SUPABASE_BIN to it, or put supabase on PATH (https://supabase.com/docs/guides/cli)"
fi
if [ -n "$cli" ]; then ok "Supabase CLI: $cli_shown"; fi

if [ -f "$env_file" ]; then
  read_env_file
  ok "$env_file read (${#env_names[@]} names)"
else
  fix "$env_file is missing: cp supabase/.env.example supabase/.env, then fill it in"
fi

if [ -f "$env_file" ]; then
  before_required=$problems
  require_value APP_KEY "a long random string, such as the output of openssl rand -hex 24 (the APK carries the same value)"
  require_value DASHBOARD_BASE_URL "the URL of the family dashboard, without a trailing slash"

  case $(provider_setting LLM_PROVIDER claude) in
    claude) require_value ANTHROPIC_API_KEY "an Anthropic Console API key with credits" ;;
    gemini)
      require_value GEMINI_API_KEY "a Gemini API key"
      require_value GEMINI_MODEL "an exact Gemini model ID"
      ;;
    *) fix "LLM_PROVIDER in $env_file must be claude or gemini" ;;
  esac

  stt_provider=$(provider_setting STT_PROVIDER elevenlabs)
  tts_provider=$(provider_setting TTS_PROVIDER elevenlabs)
  case $stt_provider in
    elevenlabs | sarvam) ;;
    *) fix "STT_PROVIDER in $env_file must be elevenlabs or sarvam" ;;
  esac
  case $tts_provider in
    elevenlabs | sarvam) ;;
    *) fix "TTS_PROVIDER in $env_file must be elevenlabs or sarvam" ;;
  esac
  if [ "$stt_provider" = elevenlabs ] || [ "$tts_provider" = elevenlabs ]; then
    require_value ELEVENLABS_API_KEY "an ElevenLabs API key"
  fi
  if [ "$tts_provider" = elevenlabs ]; then
    require_value ELEVENLABS_VOICE_ID "the ElevenLabs voice ID for the parent's languages"
  fi
  if [ "$stt_provider" = sarvam ] || [ "$tts_provider" = sarvam ]; then
    require_value SARVAM_API_KEY "a Sarvam API key"
  fi
  if [ "$problems" = "$before_required" ]; then ok "the required values are set"; fi

  dashboard=$(env_get DASHBOARD_BASE_URL)
  if [ -n "$dashboard" ]; then
    case $dashboard in
      http://* | https://*) ;;
      *) warn "DASHBOARD_BASE_URL does not start with https://, so dashboard links will not open" ;;
    esac
    case $dashboard in
      */) warn "DASHBOARD_BASE_URL ends with /: drop it, or dashboard links get a double slash" ;;
    esac
  fi

  fcm_project=$(env_get FCM_PROJECT_ID)
  fcm_json=$(env_get FCM_SERVICE_ACCOUNT_JSON)
  if [ -z "$fcm_project" ] && [ -z "$fcm_json" ]; then
    warn "FCM_PROJECT_ID and FCM_SERVICE_ACCOUNT_JSON are empty: push alerts to family phones stay off (CH-35)"
  elif [ -z "$fcm_json" ]; then
    warn "FCM_SERVICE_ACCOUNT_JSON is empty: push alerts stay off until both FCM values are set"
  else
    if [ -z "$fcm_project" ]; then warn "FCM_PROJECT_ID is empty: push alerts stay off until both FCM values are set"; fi
    check_fcm_json "$fcm_json" "$fcm_project"
  fi
  if [ -z "$(env_get CRON_SECRET)" ]; then warn "CRON_SECRET is empty: the daily digest stays off (CH-36)"; fi
fi

# The secrets: every entry except SUPABASE_* names and empty values (secretEntries in checks.ts),
# each of which the temporary env file must carry unchanged (formatEnvFile in checks.ts).
secret_names=()
secret_values=()
platform_names=()
empty_names=()
i=0
while [ "$i" -lt "${#env_names[@]}" ]; do
  name=${env_names[$i]}
  value=${env_values[$i]}
  i=$((i + 1))
  case $name in SUPABASE_*) platform_names+=("$name"); continue ;; esac
  trim "$value"
  if [ -z "$REPLY" ]; then
    empty_names+=("$name")
    continue
  fi
  case $value in
    *"$nl"* | *"$cr"*) fix "$name has a line break in its value (a \\n inside double quotes?): write it on one line in single quotes"; continue ;;
    *'\') fix "$name ends in a backslash, which the CLI's env file reader misreads: set it by hand with $cli_shown secrets set"; continue ;;
    *"'"*'`'* | *'`'*"'"*) fix "$name holds both ' and \` quotes, which an env file cannot carry: set it by hand with $cli_shown secrets set"; continue ;;
  esac
  secret_names+=("$name")
  secret_values+=("$value")
done

ref=""
linked=0
ref_re='^[a-z]{20}$'
if [ -s "$ref_file" ]; then
  IFS= read -r ref < "$ref_file" || true
  trim "$ref"
  ref=$REPLY
  linked=1
fi
want_ref=${SUPABASE_PROJECT_REF:-}
if [ -z "$want_ref" ]; then want_ref=$(env_get SUPABASE_PROJECT_REF); fi
trim "$want_ref"
want_ref=$REPLY
if [ "$linked" = 1 ]; then
  ok "linked to project $ref ($ref_file)"
  if [ -n "$want_ref" ] && [ "$want_ref" != "$ref" ]; then
    warn "SUPABASE_PROJECT_REF names another project, so this deploys to the linked one, $ref; to switch, run: $cli_shown link --project-ref <ref>"
  fi
elif [ -n "$want_ref" ]; then
  if [[ $want_ref =~ $ref_re ]]; then
    ok "not linked yet: links project $want_ref (SUPABASE_PROJECT_REF) first"
    ref=$want_ref
  else
    fix "SUPABASE_PROJECT_REF is not a project ref: use the 20 lowercase letters from Dashboard > Project Settings > General > Project ID"
  fi
else
  fix "the project is not linked: put SUPABASE_PROJECT_REF=<ref> in $env_file, or run $cli_shown login and then $cli_shown link --project-ref <ref> (the ref is in Dashboard > Project Settings > General)"
fi

all_functions=()
fn_re='^\[functions\."?([A-Za-z0-9_-]+)"?][[:space:]]*(#.*)?$'
if [ -f "$config" ]; then
  while IFS= read -r line || [ -n "$line" ]; do
    if [[ $line =~ $fn_re ]]; then all_functions+=("${BASH_REMATCH[1]}"); fi
  done < "$config"
else
  fix "$config is missing: restore it from git (git checkout -- supabase/config.toml)"
fi

selected=()
if [ "$only_given" = 1 ]; then
  only_list=()
  IFS=',' read -r -a only_list <<< "$only_arg" || true
  only_unknown=0
  for name in ${only_list[@]+"${only_list[@]}"}; do
    trim "$name"
    name=$REPLY
    if [ -z "$name" ]; then continue; fi
    if in_list "$name" ${all_functions[@]+"${all_functions[@]}"}; then
      selected+=("$name")
    else
      fix "--only names $name, which is not a [functions.$name] in $config ($(join_list ${all_functions[@]+"${all_functions[@]}"}))"
      only_unknown=$((only_unknown + 1))
    fi
  done
  if [ "${#selected[@]}" = 0 ] && [ "$only_unknown" = 0 ]; then fix "--only names no function, such as --only stt,tts"; fi
else
  selected=(${all_functions[@]+"${all_functions[@]}"})
fi
deploy=()
not_written=()
for name in ${selected[@]+"${selected[@]}"}; do
  if [ -f "supabase/functions/$name/index.ts" ]; then deploy+=("$name"); else not_written+=("$name"); fi
done

if [ "$problems" -gt 0 ]; then
  echo
  echo "Preflight: $problems problem(s). Fix each FIX line above, then run supabase/deploy.sh again." >&2
  exit 1
fi

base_url="https://$ref.supabase.co/functions/v1"

# ---------------------------------------------------------------------------------------------
# Steps

if [ "$linked" = 0 ]; then
  echo
  echo "Link the project (needs $cli_shown login once, or SUPABASE_ACCESS_TOKEN)"
  run "$cli" link --project-ref "$ref"
fi

echo
echo "1. Database: apply supabase/migrations/"
if [ "$skip_db" = 1 ]; then
  echo "  left out (--skip-db)"
else
  if [ -n "${SUPABASE_DB_PASSWORD:-}" ]; then
    echo "  database password: SUPABASE_DB_PASSWORD from the shell"
  elif [ -n "$(env_get SUPABASE_DB_PASSWORD)" ]; then
    SUPABASE_DB_PASSWORD=$(env_raw SUPABASE_DB_PASSWORD)
    export SUPABASE_DB_PASSWORD
    echo "  database password: SUPABASE_DB_PASSWORD from $env_file"
  else
    echo "  database password: SUPABASE_DB_PASSWORD is not set, so the CLI asks if it needs it"
  fi
  run "$cli" db push --remote
fi

echo
echo "2. Secrets from $env_file"
if [ "$skip_secrets" = 1 ]; then
  echo "  left out (--skip-secrets)"
else
  echo "  sends ${#secret_names[@]} secrets: $(join_list ${secret_names[@]+"${secret_names[@]}"}) (values are never printed)"
  if [ "${#platform_names[@]}" -gt 0 ]; then
    echo "  not sent, the platform reserves SUPABASE_ names: $(join_list "${platform_names[@]}")"
  fi
  if [ "${#empty_names[@]}" -gt 0 ]; then echo "  not sent, empty: $(join_list "${empty_names[@]}")"; fi
  if [ "$dry_run" = 1 ]; then
    printf '  [dry run] %s secrets set --env-file <temporary file with the %s secrets above>\n' "$cli_shown" "${#secret_names[@]}"
  else
    tmpdir=${TMPDIR:-/tmp}
    secrets_tmp=$(mktemp "${tmpdir%/}/cohelper-secrets.XXXXXX")
    chmod 600 "$secrets_tmp"
    i=0
    while [ "$i" -lt "${#secret_names[@]}" ]; do
      case ${secret_values[$i]} in
        *"'"*) printf '%s=`%s`\n' "${secret_names[$i]}" "${secret_values[$i]}" ;;
        *) printf "%s='%s'\n" "${secret_names[$i]}" "${secret_values[$i]}" ;;
      esac
      i=$((i + 1))
    done > "$secrets_tmp"
    run "$cli" secrets set --env-file "$secrets_tmp"
    rm -f "$secrets_tmp"
    secrets_tmp=""
  fi
fi

echo
echo "3. Edge Functions"
if [ "${#deploy[@]}" -gt 0 ]; then
  run "$cli" functions deploy --use-api --no-verify-jwt --import-map "$import_map" "${deploy[@]}"
else
  echo "  nothing to deploy: no selected function has its index.ts yet"
fi
if [ "${#not_written[@]}" -gt 0 ]; then
  echo "  skipped, no supabase/functions/<name>/index.ts yet: $(join_list "${not_written[@]}")"
fi

deno_cmd=deno
if [ -x .tools/bin/deno ]; then deno_cmd=.tools/bin/deno; fi
echo
echo "4. Next: the smoke test"
echo "  Functions base URL: $base_url"
echo "  From the repo root, run:"
echo "    $deno_cmd run --allow-net --allow-env --allow-read --config supabase/functions/deno.json supabase/functions/_smoke/smoke.ts --base $base_url"
echo "  Add --wav <16 kHz clip.wav> to check /stt, and --with-push to send one real push alert."

echo
echo "5. Still manual"
cron_note=""
if [ -z "$(env_get CRON_SECRET)" ]; then cron_note=" (set CRON_SECRET in $env_file first)"; fi
echo "  - Daily digest (CH-36)$cron_note: add two Vault secrets in the dashboard's SQL editor:"
echo "      select vault.create_secret('$base_url/daily-digest', 'digest_url');"
echo "      select vault.create_secret('<the CRON_SECRET value from $env_file>', 'cron_secret');"
if [ "$tts_provider" = elevenlabs ]; then
  echo "  - ElevenLabs voice (CH-31 step 3): ELEVENLABS_VOICE_ID should be a multilingual voice that"
  echo "    sounds natural in Hindi and Tamil. After changing it, run supabase/deploy.sh --skip-db again."
  if [ "$(provider_setting ELEVENLABS_TTS_MODEL eleven_v4_turbo)" = eleven_v4_turbo ]; then
    echo "    If the REST API rejects eleven_v4_turbo, set ELEVENLABS_TTS_MODEL=eleven_v3 for REST support,"
    echo "    or use TTS_PROVIDER=sarvam and SARVAM_API_KEY for speech with adjustable pace."
  fi
fi
echo "  - android/secrets.properties (untracked; copy android/secrets.properties.example):"
echo "      BACKEND_BASE_URL=$base_url"
echo "      APP_KEY=<the APP_KEY value from $env_file>"

if [ "$dry_run" = 1 ]; then
  echo
  echo "Dry run: nothing was run and no file was written."
fi
