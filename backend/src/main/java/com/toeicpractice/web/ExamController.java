package com.toeicpractice.web;

import java.util.List;

import org.springframework.web.bind.annotation.*;

import com.toeicpractice.auth.AuthInterceptor;
import com.toeicpractice.auth.AuthService.Session;
import com.toeicpractice.exam.ExamService;

/** Practice. Every exam belongs to the account that created it (see {@link ExamService}). */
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
    public List<ExamService.ExamSummary> list(@RequestAttribute(AuthInterceptor.SESSION) Session viewer) {
        return exams.list(viewer);
    }

    @PostMapping("/exams")
    public ExamService.ExamSummary create(@RequestBody ExamService.CreateExamRequest req,
            @RequestAttribute(AuthInterceptor.SESSION) Session viewer) {
        return exams.create(req, viewer);
    }

    /** Questions the learner should practise again. */
    @GetMapping("/exams/mistakes")
    public ExamService.Mistakes mistakes(@RequestAttribute(AuthInterceptor.SESSION) Session viewer) {
        return exams.mistakes(viewer);
    }

    @GetMapping("/exams/{id}")
    public ExamService.ExamView view(@PathVariable Long id, @RequestAttribute(AuthInterceptor.SESSION) Session viewer) {
        return exams.view(id, viewer);
    }

    @PutMapping("/exams/{id}/answers")
    public void answer(@PathVariable Long id, @RequestBody AnswerInput in,
            @RequestAttribute(AuthInterceptor.SESSION) Session viewer) {
        exams.answer(id, in.questionId(), in.choice(), viewer);
    }

    @PostMapping("/exams/{id}/submit")
    public ExamService.ExamView submit(@PathVariable Long id,
            @RequestAttribute(AuthInterceptor.SESSION) Session viewer) {
        return exams.submit(id, viewer);
    }

    @DeleteMapping("/exams/{id}")
    public void delete(@PathVariable Long id, @RequestAttribute(AuthInterceptor.SESSION) Session viewer) {
        exams.delete(id, viewer);
    }
}
