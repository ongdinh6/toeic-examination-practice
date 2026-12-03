package com.toeicpractice.explain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.toeicpractice.domain.Question;
import com.toeicpractice.domain.QuestionGroup;

class ExplanationBatchesTest {

    private final List<QuestionGroup> groups = new ArrayList<>();
    private final Map<Long, List<Question>> questions = new HashMap<>();
    private long nextId = 1000;

    private List<Question> group(int part, int count) {
        QuestionGroup g = new QuestionGroup();
        g.id = (long) groups.size() + 1;
        g.part = part;
        g.passage = part == 5 ? null : "Passage " + g.id + ".";
        groups.add(g);
        List<Question> qs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Question q = new Question();
            q.id = nextId++;
            q.groupId = g.id;
            q.number = 131 + i;
            q.answer = "A";
            qs.add(q);
        }
        questions.put(g.id, qs);
        return qs;
    }

    @Test
    void aStandardTestTakesFourCalls() {
        for (int i = 0; i < 30; i++) {
            group(5, 1);
        }
        for (int i = 0; i < 4; i++) {
            group(6, 4);
        }
        for (int n : new int[] {2, 2, 2, 2, 3, 3, 3, 4, 4, 4, 5, 5, 5, 5, 5}) {
            group(7, n);
        }
        assertEquals(List.of(30, 16, 29, 25), ExplanationBatches.of(groups, questions).stream()
                .map(batch -> batch.stream().mapToInt(i -> i.questions().size()).sum()).toList());
    }

    @Test
    void onlyQuestionsWithAnAnswerAndWithoutAnExplanationAreAsked() {
        List<Question> qs = group(7, 4);
        qs.get(0).explanation = "đã có";
        qs.get(1).answer = null;
        qs.get(2).explanation = " ";
        assertEquals(List.of(qs.get(2), qs.get(3)),
                ExplanationBatches.of(groups, questions).get(0).get(0).questions());
    }

    @Test
    void nothingToDoWhenEverythingIsExplained() {
        group(5, 1).get(0).explanation = "đã có";
        assertTrue(ExplanationBatches.of(groups, questions).isEmpty());
    }

    @Test
    void promptShowsThePassageOnceAndNamesPart6Blanks() {
        List<Question> qs = group(6, 2);
        String prompt = ExplanationBatches.prompt(ExplanationBatches.of(groups, questions).get(0));
        assertTrue(prompt.contains("Passage 1."));
        assertEquals(prompt.indexOf("Passage 1."), prompt.lastIndexOf("Passage 1."));
        assertTrue(prompt.contains("[id " + qs.get(1).id + "] Chỗ trống [[132]]"));
    }
}
