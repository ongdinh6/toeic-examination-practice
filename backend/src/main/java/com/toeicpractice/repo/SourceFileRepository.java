package com.toeicpractice.repo;

import org.springframework.data.jpa.repository.JpaRepository;

import com.toeicpractice.domain.SourceFile;

public interface SourceFileRepository extends JpaRepository<SourceFile, Long> {
}
