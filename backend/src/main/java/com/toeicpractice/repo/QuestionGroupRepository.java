package com.toeicpractice.repo;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.toeicpractice.domain.QuestionGroup;

public interface QuestionGroupRepository extends JpaRepository<QuestionGroup, Long> {
    List<QuestionGroup> findByTestIdOrderByPartAscOrdinalAsc(Long testId);

    List<QuestionGroup> findByTestIdIn(Collection<Long> testIds);

    void deleteByTestId(Long testId);
}
