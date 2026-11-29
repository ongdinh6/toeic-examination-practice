#!/usr/bin/env bash
# Imports the 10 tests of "Hackers TOEIC 2 Reading" through the backend API.
# Requires the backend running on localhost:8081 with an LLM key configured (GEMINI_API_KEY by default).
# One import job (4 model calls: Parts 5, 6, 7 + answer key) per test, 40 calls in all; on the Gemini free tier
# (~20 calls/day per model) jobs that run out of quota fail and keep their finished parts - retry them the next day
# with "Chạy lại tất cả đề lỗi" in the library.
#
# Logs in as the admin: ADMIN_USERNAME / ADMIN_PASSWORD, or app.admin.* from application-local.properties.
# Usage: scripts/import-hackers2.sh [number of tests, default 10]
set -euo pipefail

API=${API:-http://localhost:8081/api}
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
BOOK_DIR="$ROOT/hacker toeic/hacker 2"
QUESTIONS="$BOOK_DIR/HACKER 2 READING.pdf"
KEY_DIR="$BOOK_DIR/KEY RC HACKER 2"   # one answer grid image per test: "TEST 1.png" ... "TEST 10.png"
LOCAL_PROPS="$ROOT/backend/src/main/resources/application-local.properties"

prop() { grep "^$1=" "$LOCAL_PROPS" 2>/dev/null | cut -d= -f2- || true; }
USERNAME=${ADMIN_USERNAME:-$(prop app.admin.username)}
PASSWORD=${ADMIN_PASSWORD:-$(prop app.admin.password)}
: "${PASSWORD:?Set ADMIN_PASSWORD or app.admin.password in application-local.properties}"

JAR=$(mktemp)
trap 'rm -f "$JAR"' EXIT
json_id() { python -c "import json,sys; print(json.load(sys.stdin)['id'])"; }
api() { curl -sf -b "$JAR" "$@"; }

echo "Logging in as ${USERNAME:-admin}..."
curl -sf -c "$JAR" -o /dev/null -X POST "$API/auth/login" -H 'Content-Type: application/json' \
  -d "$(python -c 'import json,sys; print(json.dumps({"username": sys.argv[1], "password": sys.argv[2]}))' \
        "${USERNAME:-admin}" "$PASSWORD")"

echo "Creating book..."
BOOK_ID=$(api -X POST "$API/books" -H 'Content-Type: application/json' \
  -d '{"name":"Hackers TOEIC 2 Reading","section":"READING"}' | json_id)

echo "Uploading question book..."
QFILE_ID=$(api -F "file=@$QUESTIONS" "$API/files" | json_id)

# Test n occupies pages 2+30(n-1) .. 29+30(n-1). Page 1+30(n-1) is the test's title page and 30+30(n-1) its answer
# sheet / survey page. The text layer is noisy OCR, so the model reads the page images too.
TESTS=""
COUNT=${1:-10}   # pass 1 to import only Test 1 first and check quality/cost
for n in $(seq 1 "$COUNT"); do
  from=$((2 + 30 * (n - 1)))
  to=$((29 + 30 * (n - 1)))
  echo "Uploading key of Test $n..."
  kid=$(api -F "file=@$KEY_DIR/TEST $n.png" "$API/files" | json_id)
  TESTS+="{\"number\":$n,\"pageFrom\":$from,\"pageTo\":$to,\"keyFileId\":$kid,\"keyPageFrom\":null,\"keyPageTo\":null},"
done
TESTS="[${TESTS%,}]"

echo "Starting import..."
api -X POST "$API/imports" -H 'Content-Type: application/json' \
  -d "{\"bookId\":$BOOK_ID,\"questionFileId\":$QFILE_ID,\"keyFileId\":null,\"tests\":$TESTS}"
echo
echo "Queued. Follow progress at http://localhost:5174/library"
