package com.toeicpractice.repo;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.toeicpractice.domain.ImportJob;

public interface ImportJobRepository extends JpaRepository<ImportJob, Long> {
    List<ImportJob> findTop100ByOrderByIdDesc();

    List<ImportJob> findByStatusIn(List<ImportJob.Status> statuses);
}
