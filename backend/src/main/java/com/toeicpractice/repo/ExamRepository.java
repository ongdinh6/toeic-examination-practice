package com.toeicpractice.repo;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.toeicpractice.domain.Exam;

public interface ExamRepository extends JpaRepository<Exam, Long> {
    List<Exam> findAllByOrderByIdDesc();
}
