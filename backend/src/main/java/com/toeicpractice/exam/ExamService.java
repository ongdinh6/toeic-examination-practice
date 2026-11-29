package com.toeicpractice.exam;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.toeicpractice.auth.AuthService.Session;
import com.toeicpractice.auth.Role;
import com.toeicpractice.domain.Book;
import com.toeicpractice.domain.Exam;
import com.toeicpractice.domain.ExamQuestion;
import com.toeicpractice.domain.Question;
import com.toeicpractice.domain.QuestionGroup;
import com.toeicpractice.domain.QuestionReport;
import com.toeicpractice.domain.TestSet;
import com.toeicpractice.importing.ImportService;
import com.toeicpractice.importing.LibraryService;
import com.toeicpractice.llm.LlmClient;
import com.toeicpractice.repo.BookRepository;
import com.toeicpractice.repo.ExamQuestionRepository;
import com.toeicpractice.repo.ExamRepository;
import com.toeicpractice.repo.QuestionGroupRepository;
import com.toeicpractice.repo.QuestionReportRepository;
import com.toeicpractice.repo.QuestionRepository;
import com.toeicpractice.repo.TestSetRepository;
import com.toeicpractice.web.ApiException;

@Service
public class ExamService {

    /** First question number of each Reading part on a real answer sheet. */
    private static final Map<Integer, Integer> FIRST_NUMBER = Map.of(5, 101, 6, 131, 7, 147);
    /** Suggested seconds per question for part practice, from the usual 75-minute pacing advice. */
    private static final Map<Integer, Integer> SECONDS_PER_QUESTION = Map.of(5, 25, 6, 35, 7, 60);
    private static final int FULL_READING_SECONDS = 75 * 60;

    private final ExamRepository exams;
    private final ExamQuestionRepository examQuestions;
    private final QuestionRepository questions;
    private final QuestionGroupRepository groups;
    private final TestSetRepository tests;
    private final BookRepository books;
    private final LlmClient llm;
    private final QuestionReportRepository reports;
    private final ExamGenerator generator = new ExamGenerator(new SecureRandom());

    public ExamService(ExamRepository exams, ExamQuestionRepository examQuestions, QuestionRepository questions,
            QuestionGroupRepository groups, TestSetRepository tests, BookRepository books, LlmClient llm,
            QuestionReportRepository reports) {
        this.exams = exams;
        this.examQuestions = examQuestions;
        this.questions = questions;
        this.groups = groups;
        this.tests = tests;
        this.books = books;
        this.llm = llm;
        this.reports = reports;
    }

    // ---- DTOs ----

    public record CreateExamRequest(Exam.Mode mode, Integer part, Integer questionCount, List<Long> bookIds) {
    }

    public record ExamSummary(Long id, String title, Exam.Mode mode, Integer part, Exam.Status status,
            Instant createdAt, Instant submittedAt, Integer correctCount, int totalCount) {
        static ExamSummary of(Exam e) {
            return new ExamSummary(e.id, e.title, e.mode, e.part, e.status, e.createdAt, e.submittedAt,
                    e.correctCount, e.totalCount);
        }
    }

    /** {@code mine}: false when the admin looks at a learner's exam (read-only). */
    public record ExamView(ExamSummary summary, Integer timeLimitSeconds, List<PartScore> partScores,
            List<ExamGroup> groups, boolean mine) {
    }

    /** A learner's study journal: accuracy per part over submitted exams, and every exam. */
    public record Journal(List<PartScore> partScores, List<ExamSummary> exams) {
    }

    public record PartScore(int part, int correct, int total) {
    }

    public record ExamGroup(Long groupId, int part, QuestionGroup.GroupType groupType, String title,
            String passage, String source, Long questionFileId, List<Integer> pages, List<ExamItem> questions,
            String rawPassage) {
    }

    /** {@code answer}, {@code correct} and {@code explanation} are only filled in after submission. */
    public record ExamItem(Long questionId, int displayNumber, String prompt, Map<String, String> options,
            String choice, String answer, Boolean correct, String explanation, boolean reported) {
    }

    // ---- Create ----

    @Transactional
    public ExamSummary create(CreateExamRequest req, Session viewer) {
        if (req.mode() == null) {
            throw new ApiException(400, "Chưa chọn chế độ");
        }
        List<TestSet> published = req.bookIds() == null || req.bookIds().isEmpty()
                ? tests.findByStatus(TestSet.Status.PUBLISHED)
                : tests.findByStatusAndBookIdIn(TestSet.Status.PUBLISHED, req.bookIds());
        if (published.isEmpty()) {
            throw new ApiException(400, "Chưa có đề nào được publish trong các bộ sách đã chọn");
        }
        List<QuestionGroup> gs = groups.findByTestIdIn(published.stream().map(t -> t.id).toList());
        List<Question> qs = questions.findByGroupIdInOrderByNumber(gs.stream().map(g -> g.id).toList());
        // "Not done yet" is per learner: questions this account has already met are used last.
        Set<Long> usedQuestionIds = new HashSet<>(viewer.userId() == null
                ? examQuestions.findUsedQuestionIdsOfConfigAccounts()
                : examQuestions.findUsedQuestionIdsByUser(viewer.userId()));
        Map<Long, List<Question>> qsByGroup = qs.stream().collect(Collectors.groupingBy(q -> q.groupId));

        List<ExamGenerator.Candidate> pool = gs.stream()
                .filter(g -> qsByGroup.containsKey(g.id))
                .map(g -> new ExamGenerator.Candidate(g.id, g.testId, g.part, g.groupType, g.ordinal,
                        qsByGroup.get(g.id).size(),
                        qsByGroup.get(g.id).stream().anyMatch(q -> usedQuestionIds.contains(q.id))))
                .toList();

        Exam exam = new Exam();
        exam.userId = viewer.userId();
        exam.mode = req.mode();
        exam.status = Exam.Status.IN_PROGRESS;
        List<ExamGenerator.Candidate> chosen;
        int firstNumber;
        if (req.mode() == Exam.Mode.FULL_READING) {
            chosen = generator.fullReading(pool);
            firstNumber = 101;
            exam.timeLimitSeconds = FULL_READING_SECONDS;
        } else {
            Integer part = req.part();
            if (part == null || !FIRST_NUMBER.containsKey(part)) {
                throw new ApiException(400, "Part phải là 5, 6 hoặc 7");
            }
            int count = req.questionCount() == null || req.questionCount() < 1 ? 10 : req.questionCount();
            chosen = generator.partPractice(pool, part, count);
            firstNumber = FIRST_NUMBER.get(part);
            exam.part = part;
        }
        if (chosen.isEmpty()) {
            throw new ApiException(400, "Ngân hàng câu hỏi không đủ để tạo đề");
        }

        List<Question> ordered = new ArrayList<>();
        for (ExamGenerator.Candidate c : chosen) {
            ordered.addAll(qsByGroup.get(c.groupId()));
        }
        exam.totalCount = ordered.size();
        if (exam.mode == Exam.Mode.PART) {
            exam.timeLimitSeconds = ordered.size() * SECONDS_PER_QUESTION.get(exam.part);
            exam.title = "Luyện Part " + exam.part + " - " + ordered.size() + " câu";
        } else {
            exam.title = "Đề Reading ngẫu nhiên - " + ordered.size() + " câu";
        }
        exams.save(exam);

        for (int i = 0; i < ordered.size(); i++) {
            ExamQuestion eq = new ExamQuestion();
            eq.examId = exam.id;
            eq.position = i;
            eq.displayNumber = firstNumber + i;
            eq.questionId = ordered.get(i).id;
            examQuestions.save(eq);
        }
        exams.flush();
        return ExamSummary.of(exams.findById(exam.id).orElseThrow());
    }

    // ---- Read ----

    @Transactional(readOnly = true)
    public List<ExamSummary> list(Session viewer) {
        List<Exam> own = viewer.userId() == null
                ? exams.findByUserIdIsNullOrderByIdDesc()
                : exams.findByUserIdOrderByIdDesc(viewer.userId());
        return own.stream().map(ExamSummary::of).toList();
    }

    /** For the admin: what a registered learner has practised. */
    @Transactional(readOnly = true)
    public Journal journal(Long userId) {
        List<PartScore> parts = examQuestions.scoresPerPart(userId, Exam.Status.SUBMITTED).stream()
                .map(r -> new PartScore(((Number) r[0]).intValue(), ((Number) r[2]).intValue(),
                        ((Number) r[1]).intValue()))
                .toList();
        return new Journal(parts, exams.findByUserIdOrderByIdDesc(userId).stream().map(ExamSummary::of).toList());
    }

    /** An exam the viewer may change: their own. Someone else's is reported as missing, not as forbidden. */
    private Exam own(Long examId, Session viewer) {
        Exam exam = exams.findById(examId).orElseThrow(() -> ApiException.notFound("bài thi"));
        if (!Objects.equals(exam.userId, viewer.userId())) {
            throw ApiException.notFound("bài thi");
        }
        return exam;
    }

    @Transactional(readOnly = true)
    public ExamView view(Long examId, Session viewer) {
        Exam exam = exams.findById(examId).orElseThrow(() -> ApiException.notFound("bài thi"));
        boolean mine = Objects.equals(exam.userId, viewer.userId());
        if (!mine && viewer.role() != Role.ADMIN) {
            throw ApiException.notFound("bài thi");
        }
        boolean reveal = exam.status == Exam.Status.SUBMITTED;
        List<ExamQuestion> items = examQuestions.findByExamIdOrderByPosition(examId);
        Map<Long, Question> qById = questions.findAllById(items.stream().map(i -> i.questionId).toList())
                .stream().collect(Collectors.toMap(q -> q.id, Function.identity()));
        Map<Long, QuestionGroup> gById = groups.findAllById(qById.values().stream().map(q -> q.groupId).distinct().toList())
                .stream().collect(Collectors.toMap(g -> g.id, Function.identity()));
        Map<Long, TestSet> tById = tests.findAllById(gById.values().stream().map(g -> g.testId).distinct().toList())
                .stream().collect(Collectors.toMap(t -> t.id, Function.identity()));
        Map<Long, Book> bById = books.findAllById(tById.values().stream().map(t -> t.bookId).distinct().toList())
                .stream().collect(Collectors.toMap(b -> b.id, Function.identity()));

        Set<Long> reported = reports.findByQuestionIdInAndStatus(qById.keySet(), QuestionReport.Status.OPEN)
                .stream().map(r -> r.questionId).collect(Collectors.toSet());

        // Groups in order of their first question; questions keep exam order.
        Map<Long, List<ExamQuestion>> itemsByGroup = new LinkedHashMap<>();
        for (ExamQuestion eq : items) {
            itemsByGroup.computeIfAbsent(qById.get(eq.questionId).groupId, k -> new ArrayList<>()).add(eq);
        }
        Map<Integer, int[]> scoreByPart = new LinkedHashMap<>();
        List<ExamGroup> groupViews = new ArrayList<>();
        for (var entry : itemsByGroup.entrySet()) {
            QuestionGroup g = gById.get(entry.getKey());
            TestSet t = tById.get(g.testId);
            String passage = g.passage;
            List<ExamItem> qViews = new ArrayList<>();
            for (ExamQuestion eq : entry.getValue()) {
                Question q = qById.get(eq.questionId);
                if (passage != null) {
                    passage = passage.replace("[[" + q.number + "]]", "[[" + eq.displayNumber + "]]");
                }
                Boolean correct = reveal ? q.answer != null && q.answer.equals(eq.choice) : null;
                int[] score = scoreByPart.computeIfAbsent(g.part, k -> new int[2]);
                score[1]++;
                if (Boolean.TRUE.equals(correct)) {
                    score[0]++;
                }
                Map<String, String> options = new LinkedHashMap<>();
                options.put("A", q.optionA);
                options.put("B", q.optionB);
                options.put("C", q.optionC);
                options.put("D", q.optionD);
                qViews.add(new ExamItem(q.id, eq.displayNumber, q.prompt, options, eq.choice,
                        reveal ? q.answer : null, correct, reveal ? q.explanation : null, reported.contains(q.id)));
            }
            String source = bById.get(t.bookId).name + " - Test " + t.number;
            groupViews.add(new ExamGroup(g.id, g.part, g.groupType, renumberTitle(g.title, qViews), passage,
                    reveal ? source : null, reveal ? t.questionFileId : null,
                    reveal ? LibraryService.parsePages(g.sourcePages) : List.of(), qViews,
                    // As stored (original blank numbers), so a suggested correction can be applied as-is.
                    g.passage));
        }
        List<PartScore> partScores = reveal
                ? scoreByPart.entrySet().stream().map(e -> new PartScore(e.getKey(), e.getValue()[0], e.getValue()[1])).toList()
                : List.of();
        return new ExamView(ExamSummary.of(exam), exam.timeLimitSeconds, partScores, groupViews, mine);
    }

    /** "Questions 135-138 refer to ..." -> the numbers the questions have in this exam. */
    static String renumberTitle(String title, List<ExamItem> items) {
        if (title == null || items.isEmpty()) {
            return title;
        }
        int first = items.get(0).displayNumber();
        int last = items.get(items.size() - 1).displayNumber();
        return title.replaceFirst("(?i)(Questions?\\s+)\\d+\\s*[-–]\\s*\\d+",
                "$1" + first + "-" + last);
    }

    // ---- Answer & submit ----

    @Transactional
    public void answer(Long examId, Long questionId, String choice, Session viewer) {
        Exam exam = own(examId, viewer);
        if (exam.status != Exam.Status.IN_PROGRESS) {
            throw new ApiException(409, "Bài thi đã nộp");
        }
        ExamQuestion eq = examQuestions.findByExamIdAndQuestionId(examId, questionId)
                .orElseThrow(() -> ApiException.notFound("câu hỏi trong bài thi"));
        eq.choice = choice == null || choice.isBlank() ? null : ImportService.normalizeLetter(choice);
    }

    @Transactional
    public ExamView submit(Long examId, Session viewer) {
        Exam exam = own(examId, viewer);
        if (exam.status == Exam.Status.IN_PROGRESS) {
            List<ExamQuestion> items = examQuestions.findByExamIdOrderByPosition(examId);
            Map<Long, Question> qById = questions.findAllById(items.stream().map(i -> i.questionId).toList())
                    .stream().collect(Collectors.toMap(q -> q.id, Function.identity()));
            exam.correctCount = (int) items.stream()
                    .filter(i -> i.choice != null && i.choice.equals(qById.get(i.questionId).answer)).count();
            exam.status = Exam.Status.SUBMITTED;
            exam.submittedAt = Instant.now();
            exams.flush();
        }
        return view(examId, viewer);
    }

    @Transactional
    public void delete(Long examId, Session viewer) {
        exams.delete(own(examId, viewer));
    }

    // ---- Explanations ----

    private static final String EXPLAIN_SYSTEM = """
            Bạn là giáo viên luyện thi TOEIC cho người Việt. Giải thích ngắn gọn, rõ ràng bằng tiếng Việt, \
            dùng Markdown. Cấu trúc: (1) Dịch nghĩa câu hỏi / câu cần điền. (2) Vì sao đáp án đúng là đúng — \
            chỉ ra từ khóa, ngữ pháp hoặc câu trong đoạn văn làm căn cứ (trích nguyên văn tiếng Anh). \
            (3) Vì sao từng phương án còn lại sai. (4) Từ vựng đáng nhớ kèm nghĩa. Không dài quá 300 từ.""";

    /** Generates (once) and returns a Vietnamese explanation for a question. */
    public String explain(Long questionId) {
        Question q = questions.findById(questionId).orElseThrow(() -> ApiException.notFound("câu hỏi"));
        if (q.explanation != null) {
            return q.explanation;
        }
        if (q.answer == null) {
            throw new ApiException(400, "Câu hỏi chưa có đáp án");
        }
        QuestionGroup g = groups.findById(q.groupId).orElseThrow();
        StringBuilder prompt = new StringBuilder();
        prompt.append("TOEIC Reading Part ").append(g.part).append(".\n\n");
        if (g.passage != null) {
            prompt.append("Đoạn văn (chỗ trống được ghi là [[số câu]]):\n").append(g.passage).append("\n\n");
        }
        prompt.append("Câu ").append(q.number).append(": ").append(q.prompt).append('\n')
                .append("(A) ").append(q.optionA).append('\n')
                .append("(B) ").append(q.optionB).append('\n')
                .append("(C) ").append(q.optionC).append('\n')
                .append("(D) ").append(q.optionD).append("\n\n")
                .append("Đáp án đúng: (").append(q.answer).append(")\n")
                .append("Hãy giải thích.");
        String text = llm.ask(EXPLAIN_SYSTEM, prompt.toString()).value();
        saveExplanation(questionId, text);
        return text;
    }

    private void saveExplanation(Long questionId, String text) {
        questions.findById(questionId).ifPresent(q -> {
            q.explanation = text;
            questions.save(q);
        });
    }
}
