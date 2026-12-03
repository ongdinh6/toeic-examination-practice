package com.toeicpractice.explain;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.toeicpractice.domain.Question;
import com.toeicpractice.domain.QuestionGroup;

/** Splits a test into model calls and writes the prompt of each one. Pure, unit-tested. */
final class ExplanationBatches {

    /** Keeps a reply far below the output limit while a whole test takes only about four calls. */
    static final int MAX_QUESTIONS = 30;

    private ExplanationBatches() {
    }

    /** A passage (or a Part 5 question) with those of its questions that still need an explanation. */
    record Item(QuestionGroup group, List<Question> questions) {
    }

    /** Batches never mix parts and never split a passage, so each passage is sent once. */
    static List<List<Item>> of(List<QuestionGroup> groups, Map<Long, List<Question>> questionsByGroup) {
        List<List<Item>> batches = new ArrayList<>();
        List<Item> current = new ArrayList<>();
        int size = 0;
        for (QuestionGroup g : groups) {
            List<Question> missing = questionsByGroup.getOrDefault(g.id, List.of()).stream()
                    .filter(ExplanationBatches::needsExplanation).toList();
            if (missing.isEmpty()) {
                continue;
            }
            boolean otherPart = !current.isEmpty() && current.get(0).group().part != g.part;
            if (!current.isEmpty() && (otherPart || size + missing.size() > MAX_QUESTIONS)) {
                batches.add(current);
                current = new ArrayList<>();
                size = 0;
            }
            current.add(new Item(g, missing));
            size += missing.size();
        }
        if (!current.isEmpty()) {
            batches.add(current);
        }
        return batches;
    }

    static boolean needsExplanation(Question q) {
        return q.answer != null && (q.explanation == null || q.explanation.isBlank());
    }

    static String prompt(List<Item> batch) {
        StringBuilder p = new StringBuilder("TOEIC Reading Part ").append(batch.get(0).group().part).append(".\n");
        for (Item item : batch) {
            if (item.group().passage != null) {
                p.append("\n=== ĐOẠN VĂN ===\n").append(item.group().passage).append("\n=== HẾT ĐOẠN VĂN ===\n");
            }
            for (Question q : item.questions()) {
                p.append("\n[id ").append(q.id).append("] ");
                if (item.group().part == 6) {
                    p.append("Chỗ trống [[").append(q.number).append("]]. ");
                }
                p.append(q.prompt == null ? "" : q.prompt).append('\n')
                        .append("(A) ").append(q.optionA).append('\n')
                        .append("(B) ").append(q.optionB).append('\n')
                        .append("(C) ").append(q.optionC).append('\n')
                        .append("(D) ").append(q.optionD).append('\n')
                        .append("Đáp án đúng: (").append(q.answer).append(")\n");
            }
        }
        return p.append("\nViết giải thích cho từng câu ở trên, mỗi id đúng một mục.").toString();
    }
}
