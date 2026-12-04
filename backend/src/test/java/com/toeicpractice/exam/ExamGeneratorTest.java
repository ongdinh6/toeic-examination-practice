package com.toeicpractice.exam;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.toeicpractice.domain.QuestionGroup.GroupType;
import com.toeicpractice.exam.ExamGenerator.Candidate;

class ExamGeneratorTest {

    /** Part 7 single-passage layout of a typical test: sizes add up to 29. */
    private static final int[] SINGLE_SIZES = {2, 2, 2, 2, 3, 3, 3, 4, 4, 4};

    private long nextId = 1;

    /** A bank of {@code testCount} complete, standard Reading tests. */
    private List<Candidate> bank(int testCount, boolean seen) {
        List<Candidate> pool = new ArrayList<>();
        for (long t = 1; t <= testCount; t++) {
            for (int i = 1; i <= 30; i++) pool.add(new Candidate(nextId++, t, 5, GroupType.SINGLE, i, 1, seen, false));
            for (int i = 1; i <= 4; i++) pool.add(new Candidate(nextId++, t, 6, GroupType.PASSAGE, i, 4, seen, false));
            int ord = 1;
            for (int size : SINGLE_SIZES) pool.add(new Candidate(nextId++, t, 7, GroupType.PASSAGE, ord++, size, seen, false));
            for (int i = 0; i < 2; i++) pool.add(new Candidate(nextId++, t, 7, GroupType.DOUBLE, ord++, 5, seen, false));
            for (int i = 0; i < 3; i++) pool.add(new Candidate(nextId++, t, 7, GroupType.TRIPLE, ord++, 5, seen, false));
        }
        return pool;
    }

    private static int questions(List<Candidate> cs, int part) {
        return cs.stream().filter(c -> c.part() == part).mapToInt(Candidate::size).sum();
    }

    @Test
    void fullReadingHasStandardShapeAndMixesTests() {
        List<Candidate> exam = new ExamGenerator(new Random(42)).fullReading(bank(3, false));

        assertEquals(30, questions(exam, 5));
        assertEquals(16, questions(exam, 6));
        assertEquals(54, questions(exam, 7));
        assertEquals(exam.size(), new HashSet<>(exam.stream().map(Candidate::groupId).toList()).size(),
                "no group twice");
        assertTrue(exam.stream().map(Candidate::testId).distinct().count() > 1, "questions come from several tests");
    }

    @Test
    void partsStayInOrder() {
        List<Candidate> exam = new ExamGenerator(new Random(1)).fullReading(bank(2, false));
        List<Integer> parts = exam.stream().map(Candidate::part).toList();
        List<Integer> sorted = new ArrayList<>(parts);
        sorted.sort(null);
        assertEquals(sorted, parts);
    }

    @Test
    void unseenGroupsArePreferred() {
        List<Candidate> pool = new ArrayList<>(bank(1, true));
        pool.addAll(bank(1, false));
        List<Candidate> exam = new ExamGenerator(new Random(7)).partPractice(pool, 5, 30);
        assertEquals(30, exam.size());
        assertTrue(exam.stream().noneMatch(Candidate::seen));
    }

    /** {@code count} Part 5 questions the learner got wrong. */
    private List<Candidate> mistakes(int count) {
        List<Candidate> pool = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            pool.add(new Candidate(nextId++, 99, 5, GroupType.SINGLE, i, 1, true, true));
        }
        return pool;
    }

    @Test
    void mistakesComeBackWhileNewQuestionsRemain() {
        List<Candidate> pool = new ArrayList<>(bank(5, false));
        pool.addAll(mistakes(40));
        int total = 0;
        ExamGenerator generator = new ExamGenerator(new Random(5));
        for (int i = 0; i < 100; i++) {
            total += (int) generator.partPractice(pool, 5, 30).stream().filter(Candidate::mistake).count();
        }
        double share = total / 3000.0;
        assertEquals(ExamGenerator.MISTAKE_SHARE, share, 0.05);
    }

    @Test
    void mistakesComeBeforeKnownQuestionsWhenNothingIsNew() {
        List<Candidate> pool = new ArrayList<>(bank(2, true));
        pool.addAll(mistakes(12));
        List<Candidate> exam = new ExamGenerator(new Random(5)).partPractice(pool, 5, 30);
        assertEquals(12, exam.stream().filter(Candidate::mistake).count());
    }

    @Test
    void fullReadingKeepsItsShapeWithMistakes() {
        List<Candidate> pool = new ArrayList<>();
        for (Candidate c : bank(5, false)) {
            pool.add(new Candidate(c.groupId(), c.testId(), c.part(), c.type(), c.ordinal(), c.size(),
                    c.testId() <= 3, c.testId() <= 3 && c.groupId() % 3 == 0));
        }
        List<Candidate> exam = new ExamGenerator(new Random(11)).fullReading(pool);
        assertEquals(30, questions(exam, 5));
        assertEquals(16, questions(exam, 6));
        assertEquals(54, questions(exam, 7));
        assertEquals(exam.size(), exam.stream().map(Candidate::groupId).distinct().count(), "no group twice");
    }

    @Test
    void mistakeReviewTakesTheOldestFirstAndSortsByPart() {
        Candidate triple = new Candidate(1, 1, 7, GroupType.TRIPLE, 1, 5, true, true);
        Candidate part5 = new Candidate(2, 1, 5, GroupType.SINGLE, 1, 1, true, true);
        Candidate part6 = new Candidate(3, 1, 6, GroupType.PASSAGE, 1, 4, true, true);
        assertEquals(List.of(part5, triple), ExamGenerator.mistakes(List.of(triple, part5, part6), 6));
    }

    @Test
    void wholeTestKeepsTheBookOrderAndNothingElse() {
        List<Candidate> pool = new ArrayList<>(bank(3, true));
        List<Candidate> expected = pool.stream().filter(c -> c.testId() == 2).toList();
        Collections.shuffle(pool, new Random(1));
        assertEquals(expected, ExamGenerator.wholeTest(pool, 2, null));
        assertEquals(expected.stream().filter(c -> c.part() == 6).toList(), ExamGenerator.wholeTest(pool, 2, 6));
    }

    @Test
    void partPracticeKeepsWholePassages() {
        List<Candidate> exam = new ExamGenerator(new Random(3)).partPractice(bank(2, false), 6, 6);
        assertEquals(2, exam.size(), "6 questions need two 4-question passages");
        assertEquals(8, questions(exam, 6));
    }
}
