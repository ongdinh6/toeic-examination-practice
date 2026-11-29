package com.toeicpractice.repo;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.toeicpractice.domain.Exam;

public interface ExamRepository extends JpaRepository<Exam, Long> {
    List<Exam> findByUserIdOrderByIdDesc(Long userId);

    /** Exams of the accounts in the config (admin, shared practice account). */
    List<Exam> findByUserIdIsNullOrderByIdDesc();

    List<Exam> findByUserIdIsNotNull();
}
