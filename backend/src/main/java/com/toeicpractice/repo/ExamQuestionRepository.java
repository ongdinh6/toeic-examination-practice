package com.toeicpractice.repo;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.toeicpractice.domain.ExamQuestion;

public interface ExamQuestionRepository extends JpaRepository<ExamQuestion, Long> {
    List<ExamQuestion> findByExamIdOrderByPosition(Long examId);

    Optional<ExamQuestion> findByExamIdAndQuestionId(Long examId, Long questionId);

    boolean existsByQuestionIdIn(java.util.Collection<Long> questionIds);

    @Query("select distinct eq.questionId from ExamQuestion eq")
    List<Long> findAllUsedQuestionIds();
}
