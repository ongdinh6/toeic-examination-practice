package com.toeicpractice.repo;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.toeicpractice.domain.Question;

public interface QuestionRepository extends JpaRepository<Question, Long> {
    List<Question> findByGroupIdInOrderByNumber(Collection<Long> groupIds);

    @Query("select count(eq) > 0 from ExamQuestion eq where eq.questionId in "
            + "(select q.id from Question q where q.groupId in "
            + "(select g.id from QuestionGroup g where g.testId = :testId))")
    boolean isUsedInExams(Long testId);
}
