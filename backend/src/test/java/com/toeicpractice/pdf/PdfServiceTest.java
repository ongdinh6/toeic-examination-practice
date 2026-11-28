package com.toeicpractice.pdf;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class PdfServiceTest {

    /** The source books are git-ignored, so this only runs where they exist. */
    private static final Path HACKERS3 = Path.of("../hacker toeic/hacker 3/HACKER 3 READING_.pdf");

    @Test
    void extractedTestStaysSmallEnoughToSendInline() throws Exception {
        assumeTrue(Files.exists(HACKERS3), "Hackers 3 PDF not present");
        byte[] test1 = new PdfService().extractPages(HACKERS3, 2, 29);
        System.out.println("Hackers 3 Test 1: " + test1.length / 1024 + " KB");
        assertTrue(test1.length < 19 * 1024 * 1024, "got " + test1.length / 1024 / 1024 + " MB");
    }
}
