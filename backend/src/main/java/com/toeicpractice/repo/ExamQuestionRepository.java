package com.toeicpractice.repo;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.toeicpractice.domain.Exam;
import com.toeicpractice.domain.ExamQuestion;

public interface ExamQuestionRepository extends JpaRepository<ExamQuestion, Long> {
    List<ExamQuestion> findByExamIdOrderByPosition(Long examId);

    Optional<ExamQuestion> findByExamIdAndQuestionId(Long examId, Long questionId);

    boolean existsByQuestionIdIn(java.util.Collection<Long> questionIds);

    /** Questions this learner has already met, so new exams can prefer the others. */
    @Query("select distinct eq.questionId from ExamQuestion eq, Exam e where e.id = eq.examId and e.userId = :userId")
    List<Long> findUsedQuestionIdsByUser(@Param("userId") Long userId);

    /** Same for the accounts in the config (admin, shared practice account), whose exams have no user. */
    @Query("select distinct eq.questionId from ExamQuestion eq, Exam e where e.id = eq.examId and e.userId is null")
    List<Long> findUsedQuestionIdsOfConfigAccounts();

    /**
     * Every answer the learner gave in a submitted exam, oldest first: {questionId, part, choice, right answer}.
     * Unanswered questions and tests that are not published are left out.
     */
    @Query("select eq.questionId, g.part, eq.choice, q.answer"
            + " from ExamQuestion eq, Exam e, Question q, QuestionGroup g, TestSet t"
            + " where e.id = eq.examId and q.id = eq.questionId and g.id = q.groupId and t.id = g.testId"
            + " and e.userId = :userId and e.status = com.toeicpractice.domain.Exam.Status.SUBMITTED"
            + " and t.status = com.toeicpractice.domain.TestSet.Status.PUBLISHED"
            + " and eq.choice is not null and q.answer is not null"
            + " order by e.submittedAt, e.id, eq.position")
    List<Object[]> answersOfUser(@Param("userId") Long userId);

    /** Same for the accounts in the config, whose exams have no user. */
    @Query("select eq.questionId, g.part, eq.choice, q.answer"
            + " from ExamQuestion eq, Exam e, Question q, QuestionGroup g, TestSet t"
            + " where e.id = eq.examId and q.id = eq.questionId and g.id = q.groupId and t.id = g.testId"
            + " and e.userId is null and e.status = com.toeicpractice.domain.Exam.Status.SUBMITTED"
            + " and t.status = com.toeicpractice.domain.TestSet.Status.PUBLISHED"
            + " and eq.choice is not null and q.answer is not null"
            + " order by e.submittedAt, e.id, eq.position")
    List<Object[]> answersOfConfigAccounts();

    /** Per part of a learner's submitted exams: {part, questions, correct answers}. */
    @Query("select g.part, count(eq), sum(case when eq.choice = q.answer then 1 else 0 end)"
            + " from ExamQuestion eq, Exam e, Question q, QuestionGroup g"
            + " where e.id = eq.examId and q.id = eq.questionId and g.id = q.groupId"
            + " and e.userId = :userId and e.status = :status"
            + " group by g.part order by g.part")
    List<Object[]> scoresPerPart(@Param("userId") Long userId, @Param("status") Exam.Status status);
}
