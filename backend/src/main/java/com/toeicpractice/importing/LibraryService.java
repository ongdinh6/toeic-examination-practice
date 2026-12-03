package com.toeicpractice.importing;

import java.time.Instant;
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
import com.toeicpractice.domain.QuestionReport;
import com.toeicpractice.domain.TestSet;
import com.toeicpractice.repo.BookRepository;
import com.toeicpractice.repo.ExamQuestionRepository;
import com.toeicpractice.repo.ImportJobRepository;
import com.toeicpractice.repo.QuestionGroupRepository;
import com.toeicpractice.repo.QuestionReportRepository;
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
    private final QuestionReportRepository reports;
    private final ExamQuestionRepository examQuestions;

    public LibraryService(BookRepository books, TestSetRepository tests, QuestionGroupRepository groups,
            QuestionRepository questions, ImportJobRepository jobs, QuestionReportRepository reports,
            ExamQuestionRepository examQuestions) {
        this.books = books;
        this.tests = tests;
        this.groups = groups;
        this.questions = questions;
        this.jobs = jobs;
        this.reports = reports;
        this.examQuestions = examQuestions;
    }

    // ---- DTOs ----

    public record BookView(Long id, String name, Book.Section section, List<TestSummary> tests) {
    }

    public record TestSummary(Long id, int number, TestSet.Status status, int questionCount,
            Map<Integer, Integer> questionsPerPart, List<String> warnings, JobView latestJob, int openReports,
            int missingExplanations) {
    }

    public record JobView(Long id, Long testId, ImportJob.Status status, String currentStep, String error,
            long inputTokens, long outputTokens, long cacheReadTokens, long cacheWriteTokens) {
        static JobView of(ImportJob j) {
            return j == null ? null : new JobView(j.id, j.testId, j.status, j.currentStep, j.error,
                    j.inputTokens, j.outputTokens, j.cacheReadTokens, j.cacheWriteTokens);
        }
    }

    public record TestDetail(Long id, Long bookId, String bookName, int number, TestSet.Status status,
            Long questionFileId, List<String> warnings, Map<Integer, Integer> openReportsPerPart,
            List<GroupView> groups) {
    }

    public record GroupView(Long id, int part, QuestionGroup.GroupType groupType, int ordinal, String title,
            String passage, List<Integer> pages, List<QuestionView> questions) {
    }

    public record QuestionView(Long id, int number, String prompt, String optionA, String optionB,
            String optionC, String optionD, String answer, String explanation, List<ReportView> reports) {
        static QuestionView of(Question q, List<ReportView> reports) {
            return new QuestionView(q.id, q.number, q.prompt, q.optionA, q.optionB, q.optionC, q.optionD, q.answer,
                    q.explanation, reports);
        }
    }

    /** A learner's report about a question, with the correction they propose (fields may be null). */
    public record ReportView(Long id, Long questionId, Long examId, String reason, String suggestedPrompt,
            String suggestedOptionA, String suggestedOptionB, String suggestedOptionC, String suggestedOptionD,
            String suggestedAnswer, String suggestedPassage, QuestionReport.Status status, Instant createdAt) {
        static ReportView of(QuestionReport r) {
            return new ReportView(r.id, r.questionId, r.examId, r.reason, r.suggestedPrompt, r.suggestedOptionA,
                    r.suggestedOptionB, r.suggestedOptionC, r.suggestedOptionD, r.suggestedAnswer,
                    r.suggestedPassage, r.status, r.createdAt);
        }
    }

    public record ReportInput(Long examId, String reason, String suggestedPrompt, String suggestedOptionA,
            String suggestedOptionB, String suggestedOptionC, String suggestedOptionD, String suggestedAnswer,
            String suggestedPassage) {
    }

    public record NewQuestionInput(Integer number, String prompt, String optionA, String optionB, String optionC,
            String optionD, String answer) {
    }

    public record NewGroupInput(int part, QuestionGroup.GroupType groupType, String title, String passage,
            List<NewQuestionInput> questions) {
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
                int open = qs.isEmpty() ? 0 : reports.findByQuestionIdInAndStatus(
                        qs.stream().map(q -> q.id).toList(), QuestionReport.Status.OPEN).size();
                summaries.add(new TestSummary(t.id, t.number, t.status, qs.size(), perPart(gs, qs),
                        warnings(gs, qs), JobView.of(latestJobByTest.get(t.id)), open,
                        (int) qs.stream().filter(q -> isBlank(q.explanation)).count()));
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
        Map<Long, List<ReportView>> reportsByQuestion = qs.isEmpty() ? Map.of()
                : reports.findByQuestionIdInOrderByIdDesc(qs.stream().map(q -> q.id).toList()).stream()
                        .map(ReportView::of).collect(Collectors.groupingBy(ReportView::questionId));
        Map<Integer, Integer> openPerPart = new LinkedHashMap<>();
        List<GroupView> views = new ArrayList<>();
        for (QuestionGroup g : gs) {
            List<QuestionView> qv = new ArrayList<>();
            for (Question q : byGroup.getOrDefault(g.id, List.of())) {
                List<ReportView> rs = reportsByQuestion.getOrDefault(q.id, List.of());
                long open = rs.stream().filter(r -> r.status() == QuestionReport.Status.OPEN).count();
                if (open > 0) {
                    openPerPart.merge(g.part, (int) open, Integer::sum);
                }
                qv.add(QuestionView.of(q, rs));
            }
            views.add(new GroupView(g.id, g.part, g.groupType, g.ordinal, g.title, g.passage,
                    parsePages(g.sourcePages), qv));
        }
        return new TestDetail(t.id, b.id, b.name, t.number, t.status, t.questionFileId, warnings(gs, qs),
                openPerPart, views);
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
        List<String> before = Arrays.asList(q.optionA, q.optionB, q.optionC, q.optionD, q.answer);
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
        if (!before.equals(Arrays.asList(q.optionA, q.optionB, q.optionC, q.optionD, q.answer))) {
            q.explanation = null; // it argues for the old answer and options; the next run writes a new one
        }
        return QuestionView.of(q, List.of());
    }

    // ---- Hand-made sections ----

    /** Adds a section (a Part 5 question, or a passage with its questions) written by the user. */
    @Transactional
    public Long createGroup(Long testId, NewGroupInput in) {
        TestSet t = tests.findById(testId).orElseThrow(() -> ApiException.notFound("đề"));
        if (!EXPECTED_PER_PART.containsKey(in.part())) {
            throw new ApiException(400, "Part phải là 5, 6 hoặc 7");
        }
        if (in.questions() == null || in.questions().isEmpty()) {
            throw new ApiException(400, "Section cần ít nhất một câu hỏi");
        }
        if (in.part() == 5 && in.questions().size() != 1) {
            throw new ApiException(400, "Mỗi section Part 5 chỉ có một câu");
        }
        if (in.part() != 5 && isBlank(in.passage())) {
            throw new ApiException(400, "Part " + in.part() + " cần có đoạn văn");
        }
        QuestionGroup.GroupType type = in.part() == 5 ? QuestionGroup.GroupType.SINGLE
                : in.groupType() == null || in.groupType() == QuestionGroup.GroupType.SINGLE
                        ? QuestionGroup.GroupType.PASSAGE : in.groupType();
        List<QuestionGroup> existing = groups.findByTestIdOrderByPartAscOrdinalAsc(t.id);
        QuestionGroup g = new QuestionGroup();
        g.testId = t.id;
        g.part = in.part();
        g.groupType = type;
        g.ordinal = existing.stream().filter(x -> x.part == in.part()).mapToInt(x -> x.ordinal).max().orElse(0) + 1;
        g.title = blankToNull(in.title());
        g.passage = in.part() == 5 ? null : in.passage().trim();
        groups.save(g);

        int next = questionsOf(existing).stream().mapToInt(q -> q.number).max().orElse(100) + 1;
        for (NewQuestionInput nq : in.questions()) {
            addQuestion(g, nq, next++);
        }
        if (t.status == TestSet.Status.EMPTY) {
            t.status = TestSet.Status.DRAFT;
        }
        return g.id;
    }

    @Transactional
    public QuestionView addQuestionToGroup(Long groupId, NewQuestionInput in) {
        QuestionGroup g = groups.findById(groupId).orElseThrow(() -> ApiException.notFound("section"));
        if (g.groupType == QuestionGroup.GroupType.SINGLE) {
            throw new ApiException(400, "Section Part 5 chỉ có một câu; hãy thêm section mới");
        }
        List<QuestionGroup> all = groups.findByTestIdOrderByPartAscOrdinalAsc(g.testId);
        int next = questionsOf(all).stream().mapToInt(q -> q.number).max().orElse(100) + 1;
        return QuestionView.of(addQuestion(g, in, next), List.of());
    }

    private Question addQuestion(QuestionGroup g, NewQuestionInput in, int defaultNumber) {
        String letter = ImportService.normalizeLetter(in.answer());
        if (letter == null) {
            throw new ApiException(400, "Mỗi câu cần đáp án A, B, C hoặc D");
        }
        if (isBlank(in.optionA()) || isBlank(in.optionB()) || isBlank(in.optionC()) || isBlank(in.optionD())) {
            throw new ApiException(400, "Mỗi câu cần đủ 4 lựa chọn A-D");
        }
        Question q = new Question();
        q.groupId = g.id;
        q.number = in.number() != null ? in.number() : defaultNumber;
        q.prompt = in.prompt() == null ? "" : in.prompt().trim();
        q.optionA = in.optionA().trim();
        q.optionB = in.optionB().trim();
        q.optionC = in.optionC().trim();
        q.optionD = in.optionD().trim();
        q.answer = letter;
        return questions.save(q);
    }

    @Transactional
    public void deleteGroup(Long groupId) {
        QuestionGroup g = groups.findById(groupId).orElseThrow(() -> ApiException.notFound("section"));
        List<Long> ids = questions.findByGroupIdInOrderByNumber(List.of(g.id)).stream().map(q -> q.id).toList();
        ensureNotUsed(ids);
        groups.delete(g);
    }

    @Transactional
    public void deleteQuestion(Long questionId) {
        Question q = questions.findById(questionId).orElseThrow(() -> ApiException.notFound("câu hỏi"));
        ensureNotUsed(List.of(q.id));
        questions.delete(q);
        questions.flush();
        if (questions.findByGroupIdInOrderByNumber(List.of(q.groupId)).isEmpty()) {
            groups.deleteById(q.groupId);
        }
    }

    private void ensureNotUsed(List<Long> questionIds) {
        if (!questionIds.isEmpty() && examQuestions.existsByQuestionIdIn(questionIds)) {
            throw new ApiException(409, "Câu hỏi đã có trong bài thi đã làm nên không thể xóa (để giữ lịch sử). "
                    + "Hãy sửa nội dung thay vì xóa.");
        }
    }

    // ---- Reports ----

    @Transactional
    public ReportView createReport(Long questionId, ReportInput in) {
        questions.findById(questionId).orElseThrow(() -> ApiException.notFound("câu hỏi"));
        if (isBlank(in.reason())) {
            throw new ApiException(400, "Cần nhập lý do báo lỗi");
        }
        String answer = blankToNull(in.suggestedAnswer());
        if (answer != null && ImportService.normalizeLetter(answer) == null) {
            throw new ApiException(400, "Đáp án đề xuất phải là A, B, C hoặc D");
        }
        QuestionReport r = new QuestionReport();
        r.questionId = questionId;
        r.examId = in.examId();
        r.reason = in.reason().trim();
        r.suggestedPrompt = blankToNull(in.suggestedPrompt());
        r.suggestedOptionA = blankToNull(in.suggestedOptionA());
        r.suggestedOptionB = blankToNull(in.suggestedOptionB());
        r.suggestedOptionC = blankToNull(in.suggestedOptionC());
        r.suggestedOptionD = blankToNull(in.suggestedOptionD());
        r.suggestedAnswer = answer == null ? null : ImportService.normalizeLetter(answer);
        r.suggestedPassage = blankToNull(in.suggestedPassage());
        r.status = QuestionReport.Status.OPEN;
        return ReportView.of(reports.save(r));
    }

    @Transactional
    public void setReportStatus(Long reportId, QuestionReport.Status status) {
        QuestionReport r = reports.findById(reportId).orElseThrow(() -> ApiException.notFound("báo lỗi"));
        r.status = status;
        r.resolvedAt = status == QuestionReport.Status.RESOLVED ? Instant.now() : null;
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

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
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
