package com.toeicpractice.exam;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class ExamServiceTest {

    private static ExamService.ExamItem item(int displayNumber) {
        return new ExamService.ExamItem(1L, displayNumber, "", Map.of(), null, null, null, null, false);
    }

    @Test
    void titleUsesExamNumbering() {
        assertEquals("Questions 131-134 refer to the following notice,",
                ExamService.renumberTitle("Questions 135-138 refer to the following notice,",
                        List.of(item(131), item(132), item(133), item(134))));
    }

    private static Object[] answer(long questionId, int part, String choice, String right) {
        return new Object[] {questionId, part, choice, right};
    }

    @Test
    void onlyTheLatestAnswerDecidesWhetherAQuestionIsAMistake() {
        Map<Long, Integer> open = ExamService.openMistakes(List.of(
                answer(1, 5, "A", "B"),   // wrong, then corrected
                answer(2, 5, "A", "B"),   // wrong twice: moves behind 3
                answer(3, 7, "C", "D"),
                answer(4, 6, "A", "A"),   // right, then wrong
                answer(1, 5, "B", "B"),
                answer(2, 5, "C", "B"),
                answer(4, 6, "D", "A")));
        assertEquals(List.of(3L, 2L, 4L), List.copyOf(open.keySet()));
        assertEquals(List.of(7, 5, 6), List.copyOf(open.values()));
    }

    @Test
    void examIsNamedAfterTheChosenTests() {
        Map<String, List<Integer>> chosen = new LinkedHashMap<>();
        chosen.put("Hackers 3", List.of(4));
        assertEquals("Hackers 3 - Test 4", ExamService.title(chosen, ""));
        chosen.put("Hackers 2", List.of(1, 2, 3, 5, 7, 8));
        assertEquals("Hackers 3 - Test 4 + Hackers 2 - Test 1-3, 5, 7, 8 - Part 5 (40 câu)",
                ExamService.title(chosen, " - Part 5 (40 câu)"));
        chosen.put("x".repeat(200), List.of(1));
        String cut = ExamService.title(chosen, " - Full Reading");
        assertEquals(200, cut.length());
        assertEquals("… - Full Reading", cut.substring(184));
    }

    @Test
    void titleWithoutRangeIsUnchanged() {
        assertEquals("Read the e-mail.", ExamService.renumberTitle("Read the e-mail.", List.of(item(147))));
    }
}
