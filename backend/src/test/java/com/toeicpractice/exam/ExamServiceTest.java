package com.toeicpractice.exam;

import static org.junit.jupiter.api.Assertions.assertEquals;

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

    @Test
    void titleWithoutRangeIsUnchanged() {
        assertEquals("Read the e-mail.", ExamService.renumberTitle("Read the e-mail.", List.of(item(147))));
    }
}
