#!/usr/bin/env bash
# Imports the 10 tests of "Hackers TOEIC 3 Reading" through the backend API.
# Requires the backend running on localhost:8081 with an LLM key configured (GEMINI_API_KEY by default).
# One import job (4 model calls) per test; on the Gemini free tier jobs may wait for rate limits.
# Usage: scripts/import-hackers3.sh [number of tests, default 10]
set -euo pipefail

API=${API:-http://localhost:8081/api}
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
QUESTIONS="$ROOT/hacker toeic/hacker 3/HACKER 3 READING_.pdf"
KEY="$ROOT/hacker toeic/hacker 3/KEY _ HACKER 3 READING_.pdf"

json_id() { python -c "import json,sys; print(json.load(sys.stdin)['id'])"; }

echo "Creating book..."
BOOK_ID=$(curl -sf -X POST "$API/books" -H 'Content-Type: application/json' \
  -d '{"name":"Hackers TOEIC 3 Reading","section":"READING"}' | json_id)

echo "Uploading question book (~90 MB)..."
QFILE_ID=$(curl -sf -F "file=@$QUESTIONS" "$API/files" | json_id)
echo "Uploading answer key..."
KFILE_ID=$(curl -sf -F "file=@$KEY" "$API/files" | json_id)

# Test n occupies pages 2+29(n-1) .. 29+29(n-1); pages 1, 30, 59, ... are dividers.
# The answer grid of each test is on the first page of its section in the key PDF.
KEY_PAGES=(2 10 19 27 35 43 52 60 69 77)
TESTS=""
COUNT=${1:-10}   # pass 1 to import only Test 1 first and check quality/cost
for n in $(seq 1 "$COUNT"); do
  from=$((2 + 29 * (n - 1)))
  to=$((29 + 29 * (n - 1)))
  kp=${KEY_PAGES[$((n - 1))]}
  TESTS+="{\"number\":$n,\"pageFrom\":$from,\"pageTo\":$to,\"keyPageFrom\":$kp,\"keyPageTo\":$kp},"
done
TESTS="[${TESTS%,}]"

echo "Starting import..."
curl -sf -X POST "$API/imports" -H 'Content-Type: application/json' \
  -d "{\"bookId\":$BOOK_ID,\"questionFileId\":$QFILE_ID,\"keyFileId\":$KFILE_ID,\"tests\":$TESTS}"
echo
echo "Queued. Follow progress at http://localhost:5174/library"
