package com.toeicpractice.importing;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import org.springframework.stereotype.Component;

import com.toeicpractice.importing.ExtractionModels.ExtractedAnswers;
import com.toeicpractice.importing.ExtractionModels.ExtractedGroup;
import com.toeicpractice.importing.ExtractionModels.ExtractedPart;
import com.toeicpractice.llm.LlmClient;

/** Turns the pages of one TOEIC Reading test into structured question groups by asking the model. */
@Component
public class TestExtractor {

    /** Kept identical across calls so the cached prefix (system + PDF) is reused for every part. */
    static final String SYSTEM_PROMPT = """
            You turn pages of a TOEIC Reading test book into structured data for a question bank. \
            The pages come from a PDF that may have been scanned or OCR'd, and may use a two-column layout.

            How to read the pages:
            - Reconstruct the real reading order: in two-column pages, question numbers run down one column, then the next.
            - Copy the English text exactly as printed. Fix only obvious OCR damage where the intended text is certain \
            (for example "Eating Weil" -> "Eating Well", "admm@healthnotexom" -> "admin@healthnote.com", split or merged words). \
            Never paraphrase, shorten, or "improve" the text: these are exam items and every word matters.
            - Ignore page numbers, running headers and footers, test and part directions, copyright lines, \
            watermarks and any Korean text.
            - Do not answer the questions and do not add explanations.

            How to format the output:
            - "passage" is Markdown. Keep paragraph breaks and headings. Put e-mail and memo header fields \
            (To, From, Subject, Date, ...) on separate lines. Write tables as Markdown tables and forms as "Label: value" lines.
            - When a group has several texts (DOUBLE or TRIPLE), separate the texts with a line containing only ---.
            - For a picture or logo without text, write a short description in italics, e.g. *[Logo: Bulk Land Supermarket]*.
            - Part 6: replace each blank in the passage with [[N]], where N is the question number for that blank. \
            For a sentence-insertion question, put its [[N]] where the missing sentence goes.
            - Part 7: keep position markers such as [1], [2], [3], [4] exactly where they appear in the text.
            - "prompt" is the question stem without its number. Part 6 questions usually have no stem: use "".
            - Options go in optionA..optionD without the "(A)" letters.
            """;

    private final LlmClient llm;

    public TestExtractor(LlmClient llm) {
        this.llm = llm;
    }

    public record PartRequest(int part, String label, String instruction) {
    }

    /** One request per part, in the order they appear in the test. Part 7 is the longest and goes last. */
    static final List<PartRequest> READING_PARTS = List.of(
            new PartRequest(5, "Part 5 (câu 101-130)", """
                    Extract Part 5: questions 101-130 (incomplete sentences). \
                    Each question is its own group with groupType SINGLE, title "" and passage "". \
                    Put the sentence with its blank (written as -------) in "prompt"."""),
            new PartRequest(6, "Part 6 (câu 131-146)", """
                    Extract Part 6: questions 131-146 (text completion). \
                    Each text and its four questions is one group with groupType PASSAGE. \
                    Use the "Questions X-Y refer to the following ..." line as the title."""),
            new PartRequest(7, "Part 7 (câu 147-200)", """
                    Extract Part 7: questions 147-200 (reading comprehension). \
                    Every "Questions X-Y refer to the following ..." set is one group, with that line as its title. \
                    groupType is PASSAGE when the set has one text, DOUBLE for two texts, TRIPLE for three texts."""));

    public record ParsedGroup(int part, ExtractedGroup group) {
    }

    /**
     * Extracts every part that is not in {@code done} yet.
     *
     * @param testPdf    the pages of one test
     * @param done       parts already extracted by an earlier attempt, keyed by part number; skipped here
     * @param progress   receives a short label before each model call
     * @param onPartDone called after each successful call, so the caller can save a checkpoint
     */
    public List<ParsedGroup> extractQuestions(byte[] testPdf, Map<Integer, ExtractedPart> done,
            Consumer<String> progress, BiConsumer<Integer, LlmClient.Result<ExtractedPart>> onPartDone) {
        List<LlmClient.Input> inputs = List.of(LlmClient.Input.pdf(testPdf));
        List<ParsedGroup> groups = new ArrayList<>();
        for (PartRequest req : READING_PARTS) {
            ExtractedPart part = done.get(req.part());
            if (part == null) {
                progress.accept("Đang trích xuất " + req.label());
                var result = llm.extract(SYSTEM_PROMPT, inputs, req.instruction(), ExtractedPart.class);
                onPartDone.accept(req.part(), result);
                part = result.value();
            }
            for (ExtractedGroup g : part.groups()) {
                groups.add(new ParsedGroup(req.part(), g));
            }
        }
        return groups;
    }

    public LlmClient.Result<ExtractedAnswers> extractAnswers(LlmClient.Input key, int testNumber) {
        String instruction = """
                This is the answer key of a TOEIC Reading test book. Extract the correct answer letter for every \
                question from 101 to 200 of TEST %d. If the pages show keys for several tests, use only TEST %d. \
                Ignore translations and explanations; only the answer letters matter.""".formatted(testNumber, testNumber);
        return llm.extract("You read answer keys of TOEIC test books and return them as data.",
                List.of(key), instruction, ExtractedAnswers.class);
    }
}
