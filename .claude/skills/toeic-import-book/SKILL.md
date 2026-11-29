---
name: toeic-import-book
description: Import a TOEIC test book (question PDF + answer key PDF or images) into this app's question bank and verify the result. Use whenever the user wants to add, import, load or "đưa vào" a new book or more tests (Hackers, YBM, ETS, …), finish or retry imports that failed (e.g. Gemini quota), work out a book's page ranges, or check imported tests for wrong answers, missing questions or bad passages — even if they only say "import Hackers 2", "chạy tiếp các đề lỗi" or "kiểm tra đề vừa import".
---

# Import a TOEIC book

The app turns a book into structured questions with an LLM, one background job per test, and leaves each test as a
**draft** for the user to review and publish. Your job is to get the page ranges right, run the import within the
free-tier limits, and prove the result is correct before anyone practises on it. Wrong page ranges or a wrong answer
key silently teach the learner wrong answers, so verification matters more than speed.

Architecture details: `docs/ARCHITECTURE.md` (import pipeline). Known books: "Source material notes" in `CLAUDE.md`.

## 1. Make sure the app is running

Backend on :8081 and frontend on :5174 (use the `toeic-dev-run` skill if they are not up). Library API calls need the
admin session; the bundled `scripts/check_import.py` logs in by itself using `app.admin.*` from
`application-local.properties`. For other calls, log in once with curl and reuse the cookie jar:

```bash
curl -s -c /tmp/toeic.jar -X POST localhost:8081/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"<user>","password":"<password>"}'
curl -s -b /tmp/toeic.jar localhost:8081/api/imports/jobs
```

Do not print or echo the password; ask the user if it is not configured.

## 2. Understand the book before importing

Each test needs: the page range of its questions in the question PDF, and where its answers are (a page range of a key
PDF, or one image per test). Find these yourself rather than asking — the user expects you to read the book.

- **Text layer?** `pdftotext -f 1 -l 30 "<file>" - | wc -c`. Near zero characters means a scanned book (YBM): the LLM
  reads the images, which works but costs more tokens and needs closer checking.
- **Page count**: count form feeds in `pdftotext "<file>" - | tr -cd '\f' | wc -c`.
- **Test boundaries** (text layer): pages containing `101.` start Part 5; `147-` starts Part 7; `196-200` is the last
  set. Tests usually have a fixed stride (Hackers 3: 29 pages, divider pages between tests). Exclude cover/divider
  pages; include the page holding questions 196–200.
- **Scanned books**: upload the PDF first, then look at pages through `GET /api/files/{id}/pages/{n}` (renders a PNG)
  — save it and open it with the Read tool. Sample a few pages to find the stride, then confirm each boundary.
- **Answer key**: send only the page(s) holding the answer grid of each test (the LLM is told to read TEST n only, but
  a small range is cheaper and less error-prone). Separate images per test go in the per-test `keyFileId`.

Write the ranges down in a script so the import is reproducible:

- `scripts/import-hackers3.sh`: Hackers 3, 29-page stride, one key PDF.
- `scripts/import-hackers2.sh`: Hackers 2, Test n = pages `2+30(n−1)`..`29+30(n−1)`, one key image per test
  `KEY RC HACKER 2/TEST n.png`. It logs in from env or the local properties. The user keeps it out of unrelated
  branches; commit it only with Hackers 2 work.

## 3. Run the import

Through the UI (Thư viện đề → Import) or the API:

1. `POST /api/books {"name": "...", "section": "READING"}` (skip if the book exists — names are unique)
2. `POST /api/files` (multipart `file=@...`) for the question PDF and the key → file ids
3. `POST /api/imports {"bookId", "questionFileId", "keyFileId", "tests": [{"number", "pageFrom", "pageTo", "keyPageFrom", "keyPageTo", "keyFileId"?}]}`

Jobs run one at a time. Watch `GET /api/imports/jobs` (each job shows `currentStep`) with a Monitor or a background
until-loop rather than sleeping. A test takes ~4–6 minutes on Gemini.

**Free-tier limits.** Gemini allows ~20 requests/day per model, each test needs 4 (Parts 5, 6, 7 + key), and the
backend switches models when one is exhausted. When every model is out, remaining jobs fail with a quota message and
keep their finished parts as a checkpoint. Tell the user, and after the reset (~14–15h Vietnam time) retry everything
with `POST /api/imports/jobs/retry-failed` (button "Chạy lại tất cả đề lỗi"). Don't burn quota on test calls.
In practice the free tier finished about 3 tests a day for Hackers 2, so plan multi-day imports and say which tests
are still pending.

## 4. Verify — always

```bash
python -X utf8 .claude/skills/toeic-import-book/scripts/check_import.py --book "<book name or id>" \
  [--key-pdf "<key.pdf>" --key-pages 1:2,2:10,...] [--tests 5,6]
```

It reports per test: 30/16/54 per part, 2 double + 3 triple Part 7 passages, backend warnings (missing answers or
options, duplicate numbers), open learner reports, and — for keys with a text layer — every answer compared with the
key. Exit code 1 means something needs a look.

Then spot-check content the script can't judge: open one Part 6 passage (blanks as `[[131]]` in the right places) and
one Part 7 double/triple passage with a table or form (`GET /api/tests/{id}`), compared with the page image. OCR damage
that was already in the PDF's text layer (e.g. "mostlys") is copied as-is and needs a manual fix in the review page.

**Image keys** (no text layer, e.g. Hackers 2) can't be compared by the script. Read the grid yourself into a file
(one line per test: `n` followed by 100 letters in groups of 5) and diff it with the stored answers. When they
disagree, decide from the question itself: work out the correct answer from the stem and options. Don't assume your
reading is right. For Hackers 2 Tests 1–2, all 7 mismatches were misreadings of the image and the LLM was right.

## 5. Report and hand over

Summarise per test (OK / what is wrong), quota left, and what the user should do next. Leave tests as **DRAFT** —
publishing is the user's decision after review in "Duyệt / sửa", unless they explicitly asked you to publish.
Never commit the books or anything from `storage/`; they are copyrighted and git-ignored.

**Getting the tests to Render.** Imports run locally only, because Render's disk is ephemeral and it has 512 MB RAM.
Once the user has published the tests, copy the data with:

```bash
RENDER_SCHEMA=toeic RENDER_DATABASE_URL='<external URL>' scripts/sync-db-to-render.sh
```

Pass `RENDER_SCHEMA=toeic`: Render's database is shared with the Portfolio app, and the script defaults to `public`.
The sync replaces **all** app data on Render, including `app_user`, so learners who registered on Render and their
exams are lost. Say so and get the user's OK before running it. It refuses to run until local and Render are on the
same Flyway version, so deploy a schema change first.
