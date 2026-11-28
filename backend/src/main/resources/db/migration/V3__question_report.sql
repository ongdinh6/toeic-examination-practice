-- Problems the learner reports while practising, with the correction they suggest.
CREATE TABLE question_report (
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
CREATE INDEX idx_report_question ON question_report (question_id);
CREATE INDEX idx_report_status ON question_report (status);
