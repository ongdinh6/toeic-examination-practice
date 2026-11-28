package com.toeicpractice.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "exam_question")
public class ExamQuestion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(name = "exam_id")
    public Long examId;
    public int position;
    @Column(name = "display_number")
    public int displayNumber;
    @Column(name = "question_id")
    public Long questionId;
    public String choice;
}
