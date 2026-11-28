-- Database schema, run by Spring at every startup (spring.sql.init.mode=always) before Hibernate validates it.
-- Every statement is idempotent (IF NOT EXISTS), so an existing database is left untouched.
-- To change the schema: edit the CREATE statement for new databases AND append an idempotent change for
-- existing ones (e.g. ALTER TABLE ... ADD COLUMN IF NOT EXISTS ...) at the end of this file.

CREATE TABLE IF NOT EXISTS book (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(200) NOT NULL UNIQUE,
    section     VARCHAR(20)  NOT NULL,          -- READING | LISTENING
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS source_file (
    id             BIGSERIAL PRIMARY KEY,
    original_name  VARCHAR(500)  NOT NULL,
    stored_path    VARCHAR(1000) NOT NULL,
    mime_type      VARCHAR(100)  NOT NULL,
    page_count     INT,                         -- NULL for images
    size_bytes     BIGINT        NOT NULL,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now()
);

-- One test (200 questions, or 100 for a reading-only book) inside a book
CREATE TABLE IF NOT EXISTS test_set (
    id                BIGSERIAL PRIMARY KEY,
    book_id           BIGINT      NOT NULL REFERENCES book (id) ON DELETE CASCADE,
    number            INT         NOT NULL,
    question_file_id  BIGINT      REFERENCES source_file (id),
    page_from         INT,
    page_to           INT,
    key_file_id       BIGINT      REFERENCES source_file (id),
    key_page_from     INT,
    key_page_to       INT,
    status            VARCHAR(20) NOT NULL,     -- EMPTY | DRAFT | PUBLISHED
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (book_id, number)
);

-- Unit of shuffling: a Part 5 question, or a passage with its questions
CREATE TABLE IF NOT EXISTS question_group (
    id            BIGSERIAL PRIMARY KEY,
    test_id       BIGINT      NOT NULL REFERENCES test_set (id) ON DELETE CASCADE,
    part          INT         NOT NULL,
    group_type    VARCHAR(20) NOT NULL,         -- SINGLE | PASSAGE | DOUBLE | TRIPLE
    ordinal       INT         NOT NULL,
    title         TEXT,
    passage       TEXT,                         -- Markdown; Part 6 blanks as [[131]]
    source_pages  VARCHAR(200)                  -- absolute page numbers in the question file, comma separated
);
CREATE INDEX IF NOT EXISTS idx_group_test ON question_group (test_id);
CREATE INDEX IF NOT EXISTS idx_group_part_type ON question_group (part, group_type);

CREATE TABLE IF NOT EXISTS question (
    id           BIGSERIAL PRIMARY KEY,
    group_id     BIGINT     NOT NULL REFERENCES question_group (id) ON DELETE CASCADE,
    number       INT        NOT NULL,           -- number in the original test
    prompt       TEXT       NOT NULL DEFAULT '',
    option_a     TEXT,
    option_b     TEXT,
    option_c     TEXT,
    option_d     TEXT,
    answer       VARCHAR(1),
    explanation  TEXT                           -- Vietnamese explanation, generated on demand
);
CREATE INDEX IF NOT EXISTS idx_question_group ON question (group_id);

CREATE TABLE IF NOT EXISTS import_job (
    id                  BIGSERIAL PRIMARY KEY,
    test_id             BIGINT      NOT NULL REFERENCES test_set (id) ON DELETE CASCADE,
    status              VARCHAR(20) NOT NULL,   -- QUEUED | RUNNING | SUCCEEDED | FAILED
    current_step        VARCHAR(200),
    error               TEXT,
    input_tokens        BIGINT      NOT NULL DEFAULT 0,
    output_tokens       BIGINT      NOT NULL DEFAULT 0,
    cache_read_tokens   BIGINT      NOT NULL DEFAULT 0,
    cache_write_tokens  BIGINT      NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    started_at          TIMESTAMPTZ,
    finished_at         TIMESTAMPTZ,
    checkpoint          TEXT                    -- results of the parts already extracted (JSON), so a retry only redoes what is missing
);

CREATE TABLE IF NOT EXISTS exam (
    id                  BIGSERIAL PRIMARY KEY,
    title               VARCHAR(200) NOT NULL,
    mode                VARCHAR(20)  NOT NULL,  -- FULL_READING | PART
    part                INT,
    time_limit_seconds  INT,
    status              VARCHAR(20)  NOT NULL,  -- IN_PROGRESS | SUBMITTED
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    submitted_at        TIMESTAMPTZ,
    correct_count       INT,
    total_count         INT          NOT NULL
);

CREATE TABLE IF NOT EXISTS exam_question (
    id              BIGSERIAL PRIMARY KEY,
    exam_id         BIGINT     NOT NULL REFERENCES exam (id) ON DELETE CASCADE,
    position        INT        NOT NULL,
    display_number  INT        NOT NULL,
    question_id     BIGINT     NOT NULL REFERENCES question (id),
    choice          VARCHAR(1),
    UNIQUE (exam_id, question_id)
);
CREATE INDEX IF NOT EXISTS idx_exam_question_exam ON exam_question (exam_id);
CREATE INDEX IF NOT EXISTS idx_exam_question_question ON exam_question (question_id);

-- Problems the learner reports while practising, with the correction they suggest.
CREATE TABLE IF NOT EXISTS question_report (
    id                  BIGSERIAL PRIMARY KEY,
    question_id         BIGINT      NOT NULL REFERENCES question (id) ON DELETE CASCADE,
    exam_id             BIGINT      REFERENCES exam (id) ON DELETE SET NULL,
    reason              TEXT        NOT NULL,
    suggested_prompt    TEXT,
    suggested_option_a  TEXT,
    suggested_option_b  TEXT,
    suggested_option_c  TEXT,
    suggested_option_d  TEXT,
    suggested_answer    VARCHAR(1),
    suggested_passage   TEXT,                   -- correction of the group's passage, if any
    status              VARCHAR(20) NOT NULL,   -- OPEN | RESOLVED
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved_at         TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS idx_report_question ON question_report (question_id);
CREATE INDEX IF NOT EXISTS idx_report_status ON question_report (status);
