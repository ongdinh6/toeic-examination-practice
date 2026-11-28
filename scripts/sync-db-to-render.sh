#!/usr/bin/env bash
# Copies the local question bank to the Render database.
#
# Why: on Render's free plan the disk is ephemeral and RAM is 512 MB, so importing books there is impractical.
# Import and review books locally, then run this script. It REPLACES all app data on Render (books, tests,
# questions, reports and exam history) with the local data, inside a single transaction.
#
# Usage:
#   RENDER_DATABASE_URL='postgresql://...' scripts/sync-db-to-render.sh
#     RENDER_DATABASE_URL  "External Database URL" from the Render Dashboard (toeic-db > Connect)
#     LOCAL_DB_URL         optional, default postgresql://postgres@localhost:5433/toeic_practice
#                          (the password is asked for, or taken from PGPASSWORD)
#     PG_BIN               optional folder with pg_dump/psql matching the local server version
#     SYNC_YES=1           skip the confirmation prompt
#
# The Render app must have started at least once so Flyway has created the schema there.
set -euo pipefail

: "${RENDER_DATABASE_URL:?Set RENDER_DATABASE_URL to the External Database URL of toeic-db on Render}"
LOCAL_DB_URL=${LOCAL_DB_URL:-postgresql://postgres@localhost:5433/toeic_practice}
if [ -z "${PG_BIN:-}" ] && [ -d "/c/Program Files/PostgreSQL/19/bin" ]; then
  PG_BIN="/c/Program Files/PostgreSQL/19/bin"
fi
PSQL=${PG_BIN:+$PG_BIN/}psql
PG_DUMP=${PG_BIN:+$PG_BIN/}pg_dump

# Children before parents does not matter for TRUNCATE ... CASCADE, but the list must cover every app table.
TABLES=(book source_file test_set question_group question import_job exam exam_question question_report)

schema_version() {
  "$PSQL" "$1" -tAc "select coalesce(max(version::int), 0) from flyway_schema_history where success" 2>/dev/null || echo "?"
}

echo "Checking schema versions…"
local_version=$(schema_version "$LOCAL_DB_URL")
render_version=$(schema_version "$RENDER_DATABASE_URL")
echo "  local: V$local_version   render: V$render_version"
if [ "$local_version" != "$render_version" ]; then
  echo "Schema versions differ. Deploy the current code to Render (or update local) first." >&2
  exit 1
fi

counts() {
  "$PSQL" "$1" -tAc "select 'tests ' || (select count(*) from test_set) || ', questions ' || (select count(*) from question) || ', exams ' || (select count(*) from exam)"
}
echo "  local data:  $(counts "$LOCAL_DB_URL")"
echo "  render data: $(counts "$RENDER_DATABASE_URL")"

if [ "${SYNC_YES:-}" != "1" ]; then
  read -r -p "Replace ALL data on Render with the local data? [y/N] " answer
  [ "$answer" = "y" ] || [ "$answer" = "Y" ] || { echo "Cancelled."; exit 1; }
fi

dump=$(mktemp)
trap 'rm -f "$dump"' EXIT
table_args=()
for t in "${TABLES[@]}"; do table_args+=(--table "public.$t"); done

echo "Dumping local data…"
"$PG_DUMP" "$LOCAL_DB_URL" --data-only --no-owner --no-privileges "${table_args[@]}" > "$dump"

echo "Loading into Render (single transaction)…"
{
  echo "BEGIN;"
  echo "TRUNCATE $(IFS=,; echo "${TABLES[*]}") RESTART IDENTITY CASCADE;"
  # pg_dump's own header resets search_path; keep its statements but not its session-level transaction settings
  grep -vE '^SET (transaction_timeout|idle_in_transaction_session_timeout) ' "$dump"
  echo "COMMIT;"
} | "$PSQL" "$RENDER_DATABASE_URL" -v ON_ERROR_STOP=1 -q > /dev/null  # hides the setval() results

echo "Done. Render now has: $(counts "$RENDER_DATABASE_URL")"
echo "Note: uploaded PDFs are not copied, so 'Xem trang gốc' only works locally."
