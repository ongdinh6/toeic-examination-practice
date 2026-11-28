package com.toeicpractice.web;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.*;

import com.toeicpractice.exam.ExamService;

@RestController
@RequestMapping("/api")
public class ExamController {

    private final ExamService exams;

    public ExamController(ExamService exams) {
        this.exams = exams;
    }

    public record AnswerInput(Long questionId, String choice) {
    }

    @GetMapping("/exams")
    public List<ExamService.ExamSummary> list() {
        return exams.list();
    }

    @PostMapping("/exams")
    public ExamService.ExamSummary create(@RequestBody ExamService.CreateExamRequest req) {
        return exams.create(req);
    }

    @GetMapping("/exams/{id}")
    public ExamService.ExamView view(@PathVariable Long id) {
        return exams.view(id);
    }

    @PutMapping("/exams/{id}/answers")
    public void answer(@PathVariable Long id, @RequestBody AnswerInput in) {
        exams.answer(id, in.questionId(), in.choice());
    }

    @PostMapping("/exams/{id}/submit")
    public ExamService.ExamView submit(@PathVariable Long id) {
        return exams.submit(id);
    }

    @DeleteMapping("/exams/{id}")
    public void delete(@PathVariable Long id) {
        exams.delete(id);
    }

    @PostMapping("/questions/{id}/explanation")
    public Map<String, String> explain(@PathVariable Long id) {
        return Map.of("explanation", exams.explain(id));
    }
}
