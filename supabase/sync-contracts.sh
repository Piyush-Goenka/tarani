#!/usr/bin/env bash
# Copies the frozen contracts into supabase/functions/_shared/contracts/, where the Edge Functions
# import them (plan > Backend shapes). Run it after any change to contracts/:
#
#   supabase/sync-contracts.sh
#
# Copied: contracts/schemas/*.json, contracts/allowlist.json and contracts/ts/*.ts, except the
# *_test.ts files. Those tests read fixtures relative to their own folder, so a copy would fail,
# and `deno task test` in supabase/functions would discover it. Fixtures are not copied either:
# backend tests read them from contracts/fixtures/ directly.
#
# Never edit the copies. Change contracts/ (it is frozen: ask the human first) and run this again.
# supabase/functions/_shared/tests/contracts_sync_test.ts fails while a copy is stale or missing.
set -euo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
src="$(cd "$here/.." && pwd)/contracts"
dest="$here/functions/_shared/contracts"

if [ ! -d "$src" ]; then
  echo "sync-contracts: $src not found" >&2
  exit 1
fi
mkdir -p "$dest"

shopt -s nullglob
sources=()
for f in "$src"/schemas/*.json; do sources+=("$f"); done
if [ -f "$src/allowlist.json" ]; then sources+=("$src/allowlist.json"); fi
for f in "$src"/ts/*.ts; do
  case "$f" in
    *_test.ts) ;;
    *) sources+=("$f") ;;
  esac
done

# Copy everything, then delete copies whose source is gone, so the folder never lacks a file.
copied=0
names=" "
for f in ${sources[@]+"${sources[@]}"}; do
  name="$(basename "$f")"
  case "$names" in
    *" $name "*)
      echo "sync-contracts: two sources are named $name" >&2
      exit 1
      ;;
  esac
  names="$names$name "
  cp -f "$f" "$dest/$name"
  copied=$((copied + 1))
done

removed=0
for f in "$dest"/* "$dest"/.[!.]*; do
  name="$(basename "$f")"
  case "$names" in
    *" $name "*) ;;
    *)
      rm -rf "$f"
      removed=$((removed + 1))
      ;;
  esac
done

schemas=0
for f in "$src"/schemas/*.json; do schemas=$((schemas + 1)); done
echo "sync-contracts: copied $copied files ($schemas schemas) into supabase/functions/_shared/contracts, removed $removed stale"
if [ "$schemas" -eq 0 ]; then
  echo "sync-contracts: warning: contracts/schemas/ has no schemas yet" >&2
fi
