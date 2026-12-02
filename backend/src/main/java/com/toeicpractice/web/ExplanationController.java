package com.toeicpractice.web;

import org.springframework.web.bind.annotation.*;

import com.toeicpractice.explain.ExplanationService;

/** Admin only: prepares the explanations learners read after submitting an exam. */
@RestController
@RequestMapping("/api")
public class ExplanationController {

    private final ExplanationService explanations;

    public ExplanationController(ExplanationService explanations) {
        this.explanations = explanations;
    }

    /** {@code explanation} is null when there is none. */
    public record ExplanationText(String explanation) {
    }

    @GetMapping("/explanations/status")
    public ExplanationService.Status status() {
        return explanations.status();
    }

    @PostMapping("/explanations/generate")
    public ExplanationService.Status generate() {
        return explanations.start();
    }

    @PutMapping("/questions/{id}/explanation")
    public ExplanationText update(@PathVariable Long id, @RequestBody ExplanationText in) {
        return new ExplanationText(explanations.update(id, in.explanation()));
    }
}
