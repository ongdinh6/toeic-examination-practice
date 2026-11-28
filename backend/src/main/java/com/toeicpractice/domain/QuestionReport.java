package com.toeicpractice.domain;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "question_report")
public class QuestionReport {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(name = "question_id")
    public Long questionId;
    @Column(name = "exam_id")
    public Long examId;
    public String reason;
    @Column(name = "suggested_prompt")
    public String suggestedPrompt;
    @Column(name = "suggested_option_a")
    public String suggestedOptionA;
    @Column(name = "suggested_option_b")
    public String suggestedOptionB;
    @Column(name = "suggested_option_c")
    public String suggestedOptionC;
    @Column(name = "suggested_option_d")
    public String suggestedOptionD;
    @Column(name = "suggested_answer")
    public String suggestedAnswer;
    @Column(name = "suggested_passage")
    public String suggestedPassage;
    @Enumerated(EnumType.STRING)
    public Status status;
    @Column(name = "created_at", updatable = false)
    public Instant createdAt = Instant.now();
    @Column(name = "resolved_at")
    public Instant resolvedAt;

    public enum Status { OPEN, RESOLVED }
}
