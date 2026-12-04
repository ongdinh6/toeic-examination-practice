package com.toeicpractice.domain;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "exam")
public class Exam {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    /** The registered learner who took it; {@code null} for the accounts in the config. */
    @Column(name = "user_id")
    public Long userId;
    public String title;
    @Enumerated(EnumType.STRING)
    public Mode mode;
    public Integer part;
    @Column(name = "time_limit_seconds")
    public Integer timeLimitSeconds;
    @Enumerated(EnumType.STRING)
    public Status status;
    @Column(name = "created_at", updatable = false)
    public Instant createdAt = Instant.now();
    @Column(name = "submitted_at")
    public Instant submittedAt;
    @Column(name = "correct_count")
    public Integer correctCount;
    @Column(name = "total_count")
    public int totalCount;

    /**
     * FULL_READING and PART mix groups from several tests. MISTAKES: only groups holding questions the learner got
     * wrong and has not corrected since. TEST: one test of a book as printed, whole or a single part.
     */
    public enum Mode { FULL_READING, PART, MISTAKES, TEST }

    public enum Status { IN_PROGRESS, SUBMITTED }
}
