#!/usr/bin/env python3
"""Check the quality of imported TOEIC Reading tests through the running backend.

For every non-empty test of a book it reports:
  - questions per part (standard Reading: 30 / 16 / 54) and Part 7 double/triple passage counts,
  - the backend's own warnings and open learner reports,
  - optionally, answers compared with the answer-key PDF's text layer (needs `pdftotext`).

Library endpoints need the admin session. The script logs in with app.admin.username/password
read from backend/src/main/resources/application-local.properties (never printed), or with
--username/--password, or TOEIC_ADMIN_USER / TOEIC_ADMIN_PASSWORD.

Examples:
  python check_import.py --book "Hackers TOEIC 3 Reading"
  python check_import.py --book 1 --key-pdf "hacker toeic/hacker 3/KEY _ HACKER 3 READING_.pdf" \
      --key-pages 1:2,2:10,3:19,4:27,5:35,6:43,7:52,8:60,9:69,10:77
Exit code: 0 when every checked test is clean, 1 otherwise.
"""
import argparse
import http.cookiejar
import json
import os
import re
import subprocess
import sys
import urllib.error
import urllib.request
from pathlib import Path

EXPECTED = {"5": 30, "6": 16, "7": 54}
REPO = Path(__file__).resolve().parents[4]
LOCAL_CONFIG = REPO / "backend/src/main/resources/application-local.properties"


def read_local_credentials():
    if not LOCAL_CONFIG.exists():
        return None, None
    values = {}
    for line in LOCAL_CONFIG.read_text(encoding="utf-8").splitlines():
        if "=" in line and not line.lstrip().startswith("#"):
            k, v = line.split("=", 1)
            values[k.strip()] = v.strip()
    return values.get("app.admin.username"), values.get("app.admin.password")


class Api:
    def __init__(self, base):
        self.base = base.rstrip("/")
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))

    def call(self, method, path, body=None):
        data = None if body is None else json.dumps(body).encode()
        req = urllib.request.Request(self.base + path, data=data, method=method,
                                     headers={"Content-Type": "application/json"})
        try:
            with self.opener.open(req, timeout=30) as r:
                text = r.read().decode()
                return json.loads(text) if text else None
        except urllib.error.HTTPError as e:
            message = e.read().decode(errors="replace")
            raise SystemExit(f"{method} {path} -> HTTP {e.code}: {message[:200]}")
        except urllib.error.URLError as e:
            raise SystemExit(f"Backend not reachable at {self.base} ({e.reason}). Start it first (toeic-dev-run).")


def key_answers(pdf, page):
    """Answer letters for 101-200 from one page of the key PDF's text layer."""
    try:
        text = subprocess.run(["pdftotext", "-f", str(page), "-l", str(page), "-layout", pdf, "-"],
                              capture_output=True, check=True).stdout.decode("utf-8", errors="replace")
    except FileNotFoundError:
        raise SystemExit("pdftotext not found (Git for Windows ships it in /mingw64/bin).")
    return {int(n): a for n, a in re.findall(r"\b(1\d\d|200)\s*\(?\s*([A-D])\s*\)", text)}


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--api", default="http://localhost:8081/api")
    p.add_argument("--book", required=True, help="book id or exact name")
    p.add_argument("--tests", help="comma-separated test numbers to check (default: all non-empty)")
    p.add_argument("--key-pdf", help="answer-key PDF with a text layer, to compare answers")
    p.add_argument("--key-pages", help="test:page pairs for --key-pdf, e.g. 1:2,2:10")
    p.add_argument("--username")
    p.add_argument("--password")
    args = p.parse_args()

    api = Api(args.api)
    user = args.username or os.environ.get("TOEIC_ADMIN_USER")
    password = args.password or os.environ.get("TOEIC_ADMIN_PASSWORD")
    if not password:
        user, password = read_local_credentials()
    if not password:
        raise SystemExit("No admin credentials: set app.admin.* in application-local.properties or pass --username/--password.")
    api.call("POST", "/auth/login", {"username": user or "admin", "password": password})

    books = api.call("GET", "/books")
    book = next((b for b in books if str(b["id"]) == args.book or b["name"] == args.book), None)
    if not book:
        raise SystemExit(f"Book not found: {args.book}. Books: {[b['name'] for b in books]}")

    key_pages = {}
    if args.key_pages:
        key_pages = {int(t): int(pg) for t, pg in (pair.split(":") for pair in args.key_pages.split(","))}
    wanted = {int(n) for n in args.tests.split(",")} if args.tests else None

    all_ok = True
    print(f"Book: {book['name']}")
    for t in book["tests"]:
        if wanted and t["number"] not in wanted:
            continue
        job = t.get("latestJob") or {}
        if t["status"] == "EMPTY":
            print(f"  Test {t['number']:>2}: EMPTY  (job {job.get('status')}: {(job.get('error') or '')[:90]})")
            if wanted:
                all_ok = False
            continue
        detail = api.call("GET", f"/tests/{t['id']}")
        groups = detail["groups"]
        per_part = {k: sum(len(g["questions"]) for g in groups if str(g["part"]) == k) for k in EXPECTED}
        doubles = sum(1 for g in groups if g["part"] == 7 and g["groupType"] == "DOUBLE")
        triples = sum(1 for g in groups if g["part"] == 7 and g["groupType"] == "TRIPLE")
        problems = []  # per-part count mismatches are already in the backend's warnings
        if (doubles, triples) != (2, 3):
            problems.append(f"Part 7 has {doubles} double / {triples} triple passages (expected 2 / 3)")
        problems += detail["warnings"]
        open_reports = sum(detail["openReportsPerPart"].values())
        if open_reports:
            problems.append(f"{open_reports} open learner report(s)")

        answer_note = ""
        if args.key_pdf and t["number"] in key_pages:
            truth = key_answers(args.key_pdf, key_pages[t["number"]])
            got = {q["number"]: q["answer"] for g in groups for q in g["questions"]}
            wrong = sorted(n for n in truth if got.get(n) != truth[n])
            answer_note = f"  answers {len(truth) - len(wrong)}/{len(truth)} match key"
            if len(truth) < 100:
                problems.append(f"only {len(truth)} answers readable from key page {key_pages[t['number']]} (scanned key? check by eye)")
            if wrong:
                problems.append("answer mismatches: " + ", ".join(f"{n} (key {truth[n]}, got {got.get(n)})" for n in wrong[:15]))

        ok = not problems
        all_ok &= ok
        print(f"  Test {t['number']:>2}: {t['status']:<9} {per_part['5']}/{per_part['6']}/{per_part['7']}"
              f"{answer_note}  {'OK' if ok else 'CHECK'}")
        for prob in problems:
            print(f"      - {prob}")
    sys.exit(0 if all_ok else 1)


if __name__ == "__main__":
    main()
