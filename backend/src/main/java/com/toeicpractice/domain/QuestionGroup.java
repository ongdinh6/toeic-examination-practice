package com.toeicpractice.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "question_group")
public class QuestionGroup {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(name = "test_id")
    public Long testId;
    public int part;
    @Enumerated(EnumType.STRING)
    @Column(name = "group_type")
    public GroupType groupType;
    public int ordinal;
    public String title;
    public String passage;
    @Column(name = "source_pages")
    public String sourcePages;

    /** SINGLE: a stand-alone question (Part 5). PASSAGE/DOUBLE/TRIPLE: questions sharing 1/2/3 texts. */
    public enum GroupType { SINGLE, PASSAGE, DOUBLE, TRIPLE }
}
