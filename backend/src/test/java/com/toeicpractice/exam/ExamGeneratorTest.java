package com.toeicpractice.exam;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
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
            for (int i = 1; i <= 30; i++) pool.add(new Candidate(nextId++, t, 5, GroupType.SINGLE, i, 1, seen));
            for (int i = 1; i <= 4; i++) pool.add(new Candidate(nextId++, t, 6, GroupType.PASSAGE, i, 4, seen));
            int ord = 1;
            for (int size : SINGLE_SIZES) pool.add(new Candidate(nextId++, t, 7, GroupType.PASSAGE, ord++, size, seen));
            for (int i = 0; i < 2; i++) pool.add(new Candidate(nextId++, t, 7, GroupType.DOUBLE, ord++, 5, seen));
            for (int i = 0; i < 3; i++) pool.add(new Candidate(nextId++, t, 7, GroupType.TRIPLE, ord++, 5, seen));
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

    @Test
    void partPracticeKeepsWholePassages() {
        List<Candidate> exam = new ExamGenerator(new Random(3)).partPractice(bank(2, false), 6, 6);
        assertEquals(2, exam.size(), "6 questions need two 4-question passages");
        assertEquals(8, questions(exam, 6));
    }
}
