package com.toeicpractice.importing;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/** JSON shapes Claude returns through structured outputs. The JSON schema is derived from these records. */
public final class ExtractionModels {

    private ExtractionModels() {
    }

    public record ExtractedPart(List<ExtractedGroup> groups) {
    }

    public record ExtractedGroup(
            @JsonPropertyDescription("SINGLE for a stand-alone question (Part 5), PASSAGE for one text, DOUBLE for two texts, TRIPLE for three texts")
            String groupType,
            @JsonPropertyDescription("The 'Questions X-Y refer to the following ...' line, or an empty string for Part 5")
            String title,
            @JsonPropertyDescription("The shared text as Markdown, or an empty string for Part 5")
            String passage,
            @JsonPropertyDescription("1-based page numbers, within the PDF you were given, on which this group appears")
            List<Integer> pages,
            List<ExtractedQuestion> questions) {
    }

    public record ExtractedQuestion(
            @JsonPropertyDescription("Question number as printed, e.g. 147")
            int number,
            @JsonPropertyDescription("Question stem without its number; empty string when the question has no stem")
            String prompt,
            @JsonPropertyDescription("Text of option (A) without the letter")
            String optionA,
            String optionB,
            String optionC,
            String optionD) {
    }

    public record ExtractedAnswers(List<AnswerEntry> answers) {
    }

    public record AnswerEntry(int number,
            @JsonPropertyDescription("One letter: A, B, C or D")
            String answer) {
    }
}
