package com.toeicpractice.domain;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "test_set")
public class TestSet {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(name = "book_id")
    public Long bookId;
    public int number;
    @Column(name = "question_file_id")
    public Long questionFileId;
    @Column(name = "page_from")
    public Integer pageFrom;
    @Column(name = "page_to")
    public Integer pageTo;
    @Column(name = "key_file_id")
    public Long keyFileId;
    @Column(name = "key_page_from")
    public Integer keyPageFrom;
    @Column(name = "key_page_to")
    public Integer keyPageTo;
    @Enumerated(EnumType.STRING)
    public Status status;
    @Column(name = "created_at", updatable = false)
    public Instant createdAt = Instant.now();

    public enum Status { EMPTY, DRAFT, PUBLISHED }
}
