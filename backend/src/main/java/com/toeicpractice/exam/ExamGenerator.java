package com.toeicpractice.exam;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import com.toeicpractice.domain.QuestionGroup.GroupType;

/**
 * Picks question groups for a new exam from the published question bank.
 *
 * <p>The unit of shuffling is a group, never a single question, because the questions of a
 * passage cannot be separated. Groups no exam has used yet are preferred over seen ones.
 */
public class ExamGenerator {

    /** One shuffleable unit from the bank. {@code seen} = already used in an earlier exam. */
    public record Candidate(long groupId, long testId, int part, GroupType type, int ordinal, int size,
            boolean seen) {
    }

    private final Random random;

    public ExamGenerator(Random random) {
        this.random = random;
    }

    /**
     * A full Reading section shaped like a real one: 30 Part 5 questions, 4 Part 6 passages, and for
     * Part 7 the single-passage layout of a randomly chosen real test (so the sizes add up to its 29
     * questions), then 2 double and 3 triple passages.
     */
    public List<Candidate> fullReading(List<Candidate> pool) {
        Set<Long> used = new HashSet<>();
        List<Candidate> result = new ArrayList<>();
        result.addAll(pick(pool, c -> c.part() == 5, 30, used));
        result.addAll(pick(pool, c -> c.part() == 6, 4, used));
        result.addAll(part7Singles(pool, used));
        result.addAll(pick(pool, c -> c.part() == 7 && c.type() == GroupType.DOUBLE, 2, used));
        result.addAll(pick(pool, c -> c.part() == 7 && c.type() == GroupType.TRIPLE, 3, used));
        return result;
    }

    /** Groups from one part until at least {@code questionCount} questions are reached. */
    public List<Candidate> partPractice(List<Candidate> pool, int part, int questionCount) {
        List<Candidate> ordered = preferUnseen(pool.stream().filter(c -> c.part() == part).toList());
        List<Candidate> result = new ArrayList<>();
        int total = 0;
        for (Candidate c : ordered) {
            if (total >= questionCount) {
                break;
            }
            result.add(c);
            total += c.size();
        }
        // Keep the usual order inside Part 7: single passages before double before triple.
        result.sort(Comparator.comparingInt(c -> c.type().ordinal()));
        return result;
    }

    private List<Candidate> part7Singles(List<Candidate> pool, Set<Long> used) {
        Predicate<Candidate> single = c -> c.part() == 7 && c.type() == GroupType.PASSAGE;
        Map<Long, List<Candidate>> byTest = pool.stream().filter(single)
                .collect(Collectors.groupingBy(Candidate::testId));
        if (byTest.isEmpty()) {
            return List.of();
        }
        List<Long> testIds = new ArrayList<>(byTest.keySet());
        Collections.sort(testIds);
        List<Candidate> template = byTest.get(testIds.get(random.nextInt(testIds.size()))).stream()
                .sorted(Comparator.comparingInt(Candidate::ordinal)).toList();

        List<Candidate> result = new ArrayList<>();
        for (Candidate slot : template) {
            List<Candidate> sameSize = pick(pool, single.and(c -> c.size() == slot.size()), 1, used);
            if (sameSize.isEmpty()) {
                sameSize = pick(pool, single, 1, used);
            }
            result.addAll(sameSize);
        }
        return result;
    }

    private List<Candidate> pick(List<Candidate> pool, Predicate<Candidate> filter, int n, Set<Long> used) {
        List<Candidate> ordered = preferUnseen(pool.stream()
                .filter(filter).filter(c -> !used.contains(c.groupId())).toList());
        List<Candidate> chosen = ordered.subList(0, Math.min(n, ordered.size()));
        chosen.forEach(c -> used.add(c.groupId()));
        return List.copyOf(chosen);
    }

    private List<Candidate> preferUnseen(List<Candidate> candidates) {
        List<Candidate> shuffled = new ArrayList<>(candidates);
        Collections.shuffle(shuffled, random);
        shuffled.sort(Comparator.comparing(Candidate::seen)); // stable: unseen first, random within each
        return shuffled;
    }
}
