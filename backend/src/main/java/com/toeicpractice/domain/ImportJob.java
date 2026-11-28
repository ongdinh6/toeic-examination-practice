package com.toeicpractice.domain;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "import_job")
public class ImportJob {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(name = "test_id")
    public Long testId;
    @Enumerated(EnumType.STRING)
    public Status status;
    @Column(name = "current_step")
    public String currentStep;
    public String error;
    @Column(name = "input_tokens")
    public long inputTokens;
    @Column(name = "output_tokens")
    public long outputTokens;
    @Column(name = "cache_read_tokens")
    public long cacheReadTokens;
    @Column(name = "cache_write_tokens")
    public long cacheWriteTokens;
    @Column(name = "created_at", updatable = false)
    public Instant createdAt = Instant.now();
    @Column(name = "started_at")
    public Instant startedAt;
    @Column(name = "finished_at")
    public Instant finishedAt;
    /** JSON of {@code ImportService.Checkpoint}: parts already extracted, carried over on retry. */
    public String checkpoint;

    public enum Status { QUEUED, RUNNING, SUCCEEDED, FAILED }
}
