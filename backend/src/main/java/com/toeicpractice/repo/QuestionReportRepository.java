package com.toeicpractice.repo;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.toeicpractice.domain.QuestionReport;

public interface QuestionReportRepository extends JpaRepository<QuestionReport, Long> {
    List<QuestionReport> findByQuestionIdInOrderByIdDesc(Collection<Long> questionIds);

    List<QuestionReport> findByQuestionIdInAndStatus(Collection<Long> questionIds, QuestionReport.Status status);
}
