package com.toeicpractice.domain;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "source_file")
public class SourceFile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(name = "original_name")
    public String originalName;
    @Column(name = "stored_path")
    public String storedPath;
    @Column(name = "mime_type")
    public String mimeType;
    @Column(name = "page_count")
    public Integer pageCount;
    @Column(name = "size_bytes")
    public long sizeBytes;
    @Column(name = "created_at", updatable = false)
    public Instant createdAt = Instant.now();

    public boolean isPdf() {
        return "application/pdf".equals(mimeType);
    }
}
