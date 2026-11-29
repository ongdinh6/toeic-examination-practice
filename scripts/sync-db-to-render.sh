#!/usr/bin/env bash
# Copies the local question bank to the Render database.
#
# Why: on Render's free plan the disk is ephemeral and RAM is 512 MB, so importing books there is impractical.
# Import and review books locally, then run this script. It REPLACES all app data on Render (books, tests,
# questions, reports and exam history) with the local data, inside a single transaction.
#
# Usage:
#   RENDER_DATABASE_URL='postgresql://...' scripts/sync-db-to-render.sh
#     RENDER_DATABASE_URL  "External Database URL" of the shared Postgres on Render (Dashboard > database >
#                          Connect > External); its host ends in .<region>-postgres.render.com
#     LOCAL_DB_URL         optional, default postgresql://postgres@localhost:5433/portfolio
#                          (the password is asked for, or taken from PGPASSWORD)
#     LOCAL_SCHEMA         optional, schema of the app tables locally (default toeic, see app.db.schema)
#     RENDER_SCHEMA        optional, schema of the app tables on Render (default toeic, DB_SCHEMA in render.yaml).
#                          Only this schema is touched; "public" there belongs to the Portfolio app.
#     PG_BIN               optional folder with pg_dump/psql matching the local server version
#     SYNC_YES=1           skip the confirmation prompt
#
# The Render app must have started at least once so Flyway has created the schema there.
set -euo pipefail

: "${RENDER_DATABASE_URL:?Set RENDER_DATABASE_URL to the External Database URL of the Postgres on Render}"
# The Internal URL (host like dpg-xxxx-a, no domain) only resolves inside Render.
render_host=${RENDER_DATABASE_URL#*://}; render_host=${render_host#*@}; render_host=${render_host%%[:/]*}
case "$render_host" in
  *.*) ;;
  *) echo "RENDER_DATABASE_URL has host '$render_host': that is the Internal URL. Use the External one"        "(host $render_host.<region>-postgres.render.com)." >&2; exit 1 ;;
esac
LOCAL_DB_URL=${LOCAL_DB_URL:-postgresql://postgres@localhost:5433/portfolio}
LOCAL_SCHEMA=${LOCAL_SCHEMA:-toeic}
RENDER_SCHEMA=${RENDER_SCHEMA:-toeic}
if [ -z "${PG_BIN:-}" ] && [ -d "/c/Program Files/PostgreSQL/19/bin" ]; then
  PG_BIN="/c/Program Files/PostgreSQL/19/bin"
fi
PSQL=${PG_BIN:+$PG_BIN/}psql
PG_DUMP=${PG_BIN:+$PG_BIN/}pg_dump

# Children before parents does not matter for TRUNCATE ... CASCADE, but the list must cover every app table.
TABLES=(book source_file test_set question_group question import_job exam exam_question question_report)

# $1 = connection URL, $2 = schema
schema_version() {
  "$PSQL" "$1" -tAc "select coalesce(max(version::int), 0) from $2.flyway_schema_history where success" 2>/dev/null || echo "?"
}

echo "Checking schema versions…"
local_version=$(schema_version "$LOCAL_DB_URL" "$LOCAL_SCHEMA")
render_version=$(schema_version "$RENDER_DATABASE_URL" "$RENDER_SCHEMA")
echo "  local: V$local_version   render: V$render_version"
if [ "$local_version" != "$render_version" ]; then
  echo "Schema versions differ. Deploy the current code to Render (or update local) first." >&2
  exit 1
fi

counts() {
  "$PSQL" "$1" -tAc "select 'tests ' || (select count(*) from $2.test_set) || ', questions ' || (select count(*) from $2.question) || ', exams ' || (select count(*) from $2.exam)"
}
echo "  local data:  $(counts "$LOCAL_DB_URL" "$LOCAL_SCHEMA")"
echo "  render data: $(counts "$RENDER_DATABASE_URL" "$RENDER_SCHEMA")"

if [ "${SYNC_YES:-}" != "1" ]; then
  read -r -p "Replace ALL data on Render with the local data? [y/N] " answer
  [ "$answer" = "y" ] || [ "$answer" = "Y" ] || { echo "Cancelled."; exit 1; }
fi

dump=$(mktemp)
trap 'rm -f "$dump"' EXIT
table_args=()
qualified=()
for t in "${TABLES[@]}"; do
  table_args+=(--table "$LOCAL_SCHEMA.$t")
  qualified+=("$RENDER_SCHEMA.$t")
done

echo "Dumping local data…"
"$PG_DUMP" "$LOCAL_DB_URL" --data-only --no-owner --no-privileges "${table_args[@]}" > "$dump"

echo "Loading into Render (single transaction)…"
{
  echo "BEGIN;"
  echo "TRUNCATE $(IFS=,; echo "${qualified[*]}") RESTART IDENTITY CASCADE;"
  # Rename the schema only on statement lines (COPY headers, setval calls), never inside the copied data.
  # Drop session-level settings a newer pg_dump may emit that an older server does not know.
  sed -E "s/^COPY $LOCAL_SCHEMA\./COPY $RENDER_SCHEMA./; s/pg_catalog\.setval\('$LOCAL_SCHEMA\./pg_catalog.setval('$RENDER_SCHEMA./" "$dump" \
    | grep -vE '^SET (transaction_timeout|idle_in_transaction_session_timeout) '
  echo "COMMIT;"
} | "$PSQL" "$RENDER_DATABASE_URL" -v ON_ERROR_STOP=1 -q > /dev/null  # hides the setval() results

echo "Done. Render now has: $(counts "$RENDER_DATABASE_URL" "$RENDER_SCHEMA")"
echo "Note: uploaded PDFs are not copied, so 'Xem trang gốc' only works locally."
