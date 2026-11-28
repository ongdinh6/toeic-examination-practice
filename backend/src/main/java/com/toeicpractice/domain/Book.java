package com.toeicpractice.domain;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "book")
public class Book {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    public String name;
    @Enumerated(EnumType.STRING)
    public Section section;
    @Column(name = "created_at", updatable = false)
    public Instant createdAt = Instant.now();

    public enum Section { READING, LISTENING }
}
