package com.toeicpractice.importing;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.toeicpractice.domain.Book;
import com.toeicpractice.domain.ImportJob;
import com.toeicpractice.domain.Question;
import com.toeicpractice.domain.QuestionGroup;
import com.toeicpractice.domain.TestSet;
import com.toeicpractice.repo.BookRepository;
import com.toeicpractice.repo.ImportJobRepository;
import com.toeicpractice.repo.QuestionGroupRepository;
import com.toeicpractice.repo.QuestionRepository;
import com.toeicpractice.repo.TestSetRepository;
import com.toeicpractice.web.ApiException;

/** Books, tests and the review/edit/publish workflow for imported questions. */
@Service
public class LibraryService {

    /** Questions per part in a standard TOEIC Reading section. */
    static final Map<Integer, Integer> EXPECTED_PER_PART = Map.of(5, 30, 6, 16, 7, 54);

    private final BookRepository books;
    private final TestSetRepository tests;
    private final QuestionGroupRepository groups;
    private final QuestionRepository questions;
    private final ImportJobRepository jobs;

    public LibraryService(BookRepository books, TestSetRepository tests, QuestionGroupRepository groups,
            QuestionRepository questions, ImportJobRepository jobs) {
        this.books = books;
        this.tests = tests;
        this.groups = groups;
        this.questions = questions;
        this.jobs = jobs;
    }

    // ---- DTOs ----

    public record BookView(Long id, String name, Book.Section section, List<TestSummary> tests) {
    }

    public record TestSummary(Long id, int number, TestSet.Status status, int questionCount,
            Map<Integer, Integer> questionsPerPart, List<String> warnings, JobView latestJob) {
    }

    public record JobView(Long id, Long testId, ImportJob.Status status, String currentStep, String error,
            long inputTokens, long outputTokens, long cacheReadTokens, long cacheWriteTokens) {
        static JobView of(ImportJob j) {
            return j == null ? null : new JobView(j.id, j.testId, j.status, j.currentStep, j.error,
                    j.inputTokens, j.outputTokens, j.cacheReadTokens, j.cacheWriteTokens);
        }
    }

    public record TestDetail(Long id, Long bookId, String bookName, int number, TestSet.Status status,
            Long questionFileId, List<String> warnings, List<GroupView> groups) {
    }

    public record GroupView(Long id, int part, QuestionGroup.GroupType groupType, int ordinal, String title,
            String passage, List<Integer> pages, List<QuestionView> questions) {
    }

    public record QuestionView(Long id, int number, String prompt, String optionA, String optionB,
            String optionC, String optionD, String answer) {
        static QuestionView of(Question q) {
            return new QuestionView(q.id, q.number, q.prompt, q.optionA, q.optionB, q.optionC, q.optionD, q.answer);
        }
    }

    public record BookInput(String name, Book.Section section) {
    }

    public record GroupInput(String title, String passage, QuestionGroup.GroupType groupType) {
    }

    public record QuestionInput(String prompt, String optionA, String optionB, String optionC, String optionD,
            String answer) {
    }

    // ---- Books ----

    @Transactional(readOnly = true)
    public List<BookView> listBooks() {
        Map<Long, ImportJob> latestJobByTest = new HashMap<>();
        for (ImportJob j : jobs.findTop100ByOrderByIdDesc()) {
            latestJobByTest.putIfAbsent(j.testId, j);
        }
        List<BookView> result = new ArrayList<>();
        for (Book b : books.findAll().stream().sorted(Comparator.comparing(b -> b.id)).toList()) {
            List<TestSummary> summaries = new ArrayList<>();
            for (TestSet t : tests.findByBookIdOrderByNumber(b.id)) {
                List<QuestionGroup> gs = groups.findByTestIdOrderByPartAscOrdinalAsc(t.id);
                List<Question> qs = questionsOf(gs);
                summaries.add(new TestSummary(t.id, t.number, t.status, qs.size(), perPart(gs, qs),
                        warnings(gs, qs), JobView.of(latestJobByTest.get(t.id))));
            }
            result.add(new BookView(b.id, b.name, b.section, summaries));
        }
        return result;
    }

    @Transactional
    public BookView createBook(BookInput in) {
        if (in.name() == null || in.name().isBlank()) {
            throw new ApiException(400, "Tên bộ sách không được trống");
        }
        Book b = new Book();
        b.name = in.name().trim();
        b.section = in.section() == null ? Book.Section.READING : in.section();
        books.save(b);
        return new BookView(b.id, b.name, b.section, List.of());
    }

    public List<JobView> listJobs() {
        return jobs.findTop100ByOrderByIdDesc().stream().map(JobView::of).toList();
    }

    // ---- Review ----

    @Transactional(readOnly = true)
    public TestDetail testDetail(Long testId) {
        TestSet t = tests.findById(testId).orElseThrow(() -> ApiException.notFound("đề"));
        Book b = books.findById(t.bookId).orElseThrow();
        List<QuestionGroup> gs = groups.findByTestIdOrderByPartAscOrdinalAsc(t.id);
        List<Question> qs = questionsOf(gs);
        Map<Long, List<Question>> byGroup = qs.stream().collect(Collectors.groupingBy(q -> q.groupId));
        List<GroupView> views = gs.stream().map(g -> new GroupView(g.id, g.part, g.groupType, g.ordinal, g.title,
                g.passage, parsePages(g.sourcePages),
                byGroup.getOrDefault(g.id, List.of()).stream().map(QuestionView::of).toList())).toList();
        return new TestDetail(t.id, b.id, b.name, t.number, t.status, t.questionFileId, warnings(gs, qs), views);
    }

    @Transactional
    public void updateGroup(Long groupId, GroupInput in) {
        QuestionGroup g = groups.findById(groupId).orElseThrow(() -> ApiException.notFound("nhóm câu hỏi"));
        g.title = in.title();
        g.passage = in.passage();
        if (in.groupType() != null) {
            g.groupType = in.groupType();
        }
    }

    @Transactional
    public QuestionView updateQuestion(Long questionId, QuestionInput in) {
        Question q = questions.findById(questionId).orElseThrow(() -> ApiException.notFound("câu hỏi"));
        q.prompt = in.prompt() == null ? "" : in.prompt();
        q.optionA = in.optionA();
        q.optionB = in.optionB();
        q.optionC = in.optionC();
        q.optionD = in.optionD();
        String letter = ImportService.normalizeLetter(in.answer());
        if (in.answer() != null && !in.answer().isBlank() && letter == null) {
            throw new ApiException(400, "Đáp án phải là A, B, C hoặc D");
        }
        q.answer = letter;
        return QuestionView.of(q);
    }

    @Transactional
    public void setPublished(Long testId, boolean published) {
        TestSet t = tests.findById(testId).orElseThrow(() -> ApiException.notFound("đề"));
        if (t.status == TestSet.Status.EMPTY) {
            throw new ApiException(400, "Đề chưa có dữ liệu");
        }
        if (published) {
            List<Question> qs = questionsOf(groups.findByTestIdOrderByPartAscOrdinalAsc(t.id));
            long missing = qs.stream().filter(q -> q.answer == null).count();
            if (missing > 0) {
                throw new ApiException(400, "Còn " + missing + " câu chưa có đáp án");
            }
        }
        t.status = published ? TestSet.Status.PUBLISHED : TestSet.Status.DRAFT;
    }

    // ---- helpers ----

    private List<Question> questionsOf(List<QuestionGroup> gs) {
        if (gs.isEmpty()) {
            return List.of();
        }
        return questions.findByGroupIdInOrderByNumber(gs.stream().map(g -> g.id).toList());
    }

    private static Map<Integer, Integer> perPart(List<QuestionGroup> gs, List<Question> qs) {
        Map<Long, Integer> partOfGroup = gs.stream().collect(Collectors.toMap(g -> g.id, g -> g.part));
        Map<Integer, Integer> counts = new LinkedHashMap<>();
        for (Question q : qs) {
            counts.merge(partOfGroup.get(q.groupId), 1, Integer::sum);
        }
        return counts;
    }

    /** Problems the reviewer should look at before publishing. */
    static List<String> warnings(List<QuestionGroup> gs, List<Question> qs) {
        if (gs.isEmpty()) {
            return List.of();
        }
        List<String> w = new ArrayList<>();
        Map<Integer, Integer> counts = perPart(gs, qs);
        EXPECTED_PER_PART.forEach((part, expected) -> {
            int actual = counts.getOrDefault(part, 0);
            if (actual != expected) {
                w.add("Part " + part + " có " + actual + " câu (chuẩn TOEIC: " + expected + ")");
            }
        });
        List<Integer> noAnswer = qs.stream().filter(q -> q.answer == null).map(q -> q.number).toList();
        if (!noAnswer.isEmpty()) {
            w.add("Thiếu đáp án: câu " + abbreviate(noAnswer));
        }
        List<Integer> noOptions = qs.stream()
                .filter(q -> isBlank(q.optionA) || isBlank(q.optionB) || isBlank(q.optionC) || isBlank(q.optionD))
                .map(q -> q.number).toList();
        if (!noOptions.isEmpty()) {
            w.add("Thiếu lựa chọn A-D: câu " + abbreviate(noOptions));
        }
        Set<Integer> seen = new HashSet<>();
        List<Integer> dup = qs.stream().map(q -> q.number).filter(n -> !seen.add(n)).toList();
        if (!dup.isEmpty()) {
            w.add("Số câu bị trùng: " + abbreviate(dup));
        }
        return w;
    }

    private static String abbreviate(List<Integer> numbers) {
        String s = numbers.stream().limit(15).map(String::valueOf).collect(Collectors.joining(", "));
        return numbers.size() > 15 ? s + ", ... (" + numbers.size() + " câu)" : s;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    public static List<Integer> parsePages(String s) {
        if (s == null || s.isBlank()) {
            return List.of();
        }
        return Arrays.stream(s.split(",")).map(String::trim).filter(x -> !x.isEmpty()).map(Integer::valueOf).toList();
    }
}
