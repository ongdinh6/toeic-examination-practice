package com.toeicpractice.exam;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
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
 * passage cannot be separated. Groups no exam has used yet are preferred over seen ones, but a share of the
 * places goes to groups the learner got wrong and has not corrected since, so mistakes come back.
 */
public class ExamGenerator {

    /** Chance that a place is filled with an earlier mistake while there are also new groups to show. */
    static final double MISTAKE_SHARE = 0.3;

    /**
     * One shuffleable unit from the bank. {@code seen} = already used in an earlier exam; {@code mistake} = holds a
     * question the learner's latest answer got wrong.
     */
    public record Candidate(long groupId, long testId, int part, GroupType type, int ordinal, int size,
            boolean seen, boolean mistake) {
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
        List<Candidate> ordered = prioritise(pool.stream().filter(c -> c.part() == part).toList());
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

    /**
     * Only earlier mistakes, in exam order. Takes them in the given order (oldest mistake first) until at least
     * {@code questionCount} questions are reached, so what is left over comes first next time.
     */
    public static List<Candidate> mistakes(List<Candidate> oldestFirst, int questionCount) {
        List<Candidate> result = new ArrayList<>();
        int total = 0;
        for (Candidate c : oldestFirst) {
            if (total >= questionCount) {
                break;
            }
            result.add(c);
            total += c.size();
        }
        result.sort(Comparator.comparingInt(Candidate::part).thenComparing(c -> c.type().ordinal()));
        return result;
    }

    /** One test as printed in the book; {@code part} limits it to that part, {@code null} = all of it. */
    public static List<Candidate> wholeTest(List<Candidate> pool, long testId, Integer part) {
        return pool.stream()
                .filter(c -> c.testId() == testId && (part == null || c.part() == part))
                .sorted(Comparator.comparingInt(Candidate::part).thenComparingInt(Candidate::ordinal))
                .toList();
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
        List<Candidate> ordered = prioritise(pool.stream()
                .filter(filter).filter(c -> !used.contains(c.groupId())).toList());
        List<Candidate> chosen = ordered.subList(0, Math.min(n, ordered.size()));
        chosen.forEach(c -> used.add(c.groupId()));
        return List.copyOf(chosen);
    }

    /**
     * Random order with new groups first and mistakes mixed in at {@link #MISTAKE_SHARE}. Once the new groups run
     * out, the remaining mistakes come before the groups the learner already knows.
     */
    private List<Candidate> prioritise(List<Candidate> candidates) {
        List<Candidate> shuffled = new ArrayList<>(candidates);
        Collections.shuffle(shuffled, random);
        Deque<Candidate> mistakes = new ArrayDeque<>(shuffled.stream().filter(Candidate::mistake).toList());
        Deque<Candidate> unseen = new ArrayDeque<>(
                shuffled.stream().filter(c -> !c.mistake() && !c.seen()).toList());
        List<Candidate> result = new ArrayList<>();
        while (!mistakes.isEmpty() || !unseen.isEmpty()) {
            boolean mistake = unseen.isEmpty() || !mistakes.isEmpty() && random.nextDouble() < MISTAKE_SHARE;
            result.add(mistake ? mistakes.poll() : unseen.poll());
        }
        shuffled.stream().filter(c -> !c.mistake() && c.seen()).forEach(result::add);
        return result;
    }
}
