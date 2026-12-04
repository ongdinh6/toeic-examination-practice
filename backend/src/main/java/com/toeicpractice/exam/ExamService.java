package com.toeicpractice.exam;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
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
    /** A review of earlier mistakes stays short; the rest is offered again afterwards. */
    private static final int MISTAKES_PER_EXAM = 30;
    /** Size of the column exam.title. */
    private static final int MAX_TITLE = 200;

    private final ExamRepository exams;
    private final ExamQuestionRepository examQuestions;
    private final QuestionRepository questions;
    private final QuestionGroupRepository groups;
    private final TestSetRepository tests;
    private final BookRepository books;
    private final QuestionReportRepository reports;
    private final ExamGenerator generator = new ExamGenerator(new SecureRandom());

    public ExamService(ExamRepository exams, ExamQuestionRepository examQuestions, QuestionRepository questions,
            QuestionGroupRepository groups, TestSetRepository tests, BookRepository books,
            QuestionReportRepository reports) {
        this.exams = exams;
        this.examQuestions = examQuestions;
        this.questions = questions;
        this.groups = groups;
        this.tests = tests;
        this.books = books;
        this.reports = reports;
    }

    // ---- DTOs ----

    /**
     * {@code testIds}: the tests to take questions from, of any books; empty = all published ones. TEST needs exactly
     * one, and its {@code part} is optional.
     */
    public record CreateExamRequest(Exam.Mode mode, Integer part, Integer questionCount, List<Long> testIds) {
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

    /** Questions whose latest answer was wrong, in total and per part. */
    public record Mistakes(int total, Map<Integer, Integer> perPart) {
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
        Set<Long> wanted = req.testIds() == null ? Set.of() : new HashSet<>(req.testIds());
        if (req.mode() == Exam.Mode.TEST && wanted.size() != 1) {
            throw new ApiException(400, "Chọn một đề để ôn");
        }
        if (req.part() != null && !FIRST_NUMBER.containsKey(req.part())) {
            throw new ApiException(400, "Part phải là 5, 6 hoặc 7");
        }
        List<TestSet> published = wanted.isEmpty()
                ? tests.findByStatus(TestSet.Status.PUBLISHED)
                : tests.findByStatusAndIdIn(TestSet.Status.PUBLISHED, wanted);
        if (published.isEmpty()) {
            throw new ApiException(400, wanted.isEmpty() ? "Chưa có đề nào được publish" : "Đề đã chọn không còn để luyện");
        }
        List<QuestionGroup> gs = groups.findByTestIdIn(published.stream().map(t -> t.id).toList());
        List<Question> qs = questions.findByGroupIdInOrderByNumber(gs.stream().map(g -> g.id).toList());
        // "Not done yet" is per learner: questions this account has already met are used last.
        Set<Long> usedQuestionIds = new HashSet<>(viewer.userId() == null
                ? examQuestions.findUsedQuestionIdsOfConfigAccounts()
                : examQuestions.findUsedQuestionIdsByUser(viewer.userId()));
        Map<Long, Integer> mistakes = openMistakes(answersOf(viewer));
        Map<Long, List<Question>> qsByGroup = qs.stream().collect(Collectors.groupingBy(q -> q.groupId));

        List<ExamGenerator.Candidate> pool = gs.stream()
                .filter(g -> qsByGroup.containsKey(g.id))
                .map(g -> new ExamGenerator.Candidate(g.id, g.testId, g.part, g.groupType, g.ordinal,
                        qsByGroup.get(g.id).size(),
                        qsByGroup.get(g.id).stream().anyMatch(q -> usedQuestionIds.contains(q.id)),
                        qsByGroup.get(g.id).stream().anyMatch(q -> mistakes.containsKey(q.id))))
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
        } else if (req.mode() == Exam.Mode.MISTAKES) {
            chosen = ExamGenerator.mistakes(oldestMistakesFirst(pool, qs, mistakes), MISTAKES_PER_EXAM);
            if (chosen.isEmpty()) {
                throw new ApiException(400, "Bạn không còn câu sai nào cần làm lại");
            }
            // Mixed parts, so no real answer-sheet numbers. Must stay below 101: view() rewrites the [[131]] blanks
            // one by one, which only works while new and original numbers do not overlap.
            firstNumber = 1;
            exam.timeLimitSeconds = chosen.stream()
                    .mapToInt(c -> c.size() * SECONDS_PER_QUESTION.get(c.part())).sum();
        } else if (req.mode() == Exam.Mode.TEST) {
            chosen = ExamGenerator.wholeTest(pool, published.get(0).id, req.part());
            firstNumber = 0; // keeps the book's own numbers, see below
            exam.part = req.part();
        } else {
            Integer part = req.part();
            if (part == null) {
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
            exam.title = wanted.isEmpty()
                    ? "Luyện Part " + exam.part + " - " + ordered.size() + " câu"
                    : title(numbersByBook(published), " - Part " + exam.part + " (" + ordered.size() + " câu)");
        } else if (exam.mode == Exam.Mode.TEST) {
            exam.timeLimitSeconds = exam.part == null
                    ? FULL_READING_SECONDS
                    : ordered.size() * SECONDS_PER_QUESTION.get(exam.part);
            exam.title = title(numbersByBook(published), exam.part == null ? "" : " - Part " + exam.part);
        } else if (exam.mode == Exam.Mode.MISTAKES) {
            exam.title = "Ôn câu sai - " + ordered.size() + " câu";
        } else {
            exam.title = wanted.isEmpty()
                    ? "Đề Reading ngẫu nhiên - " + ordered.size() + " câu"
                    : title(numbersByBook(published), " - Full Reading");
        }
        exams.save(exam);

        for (int i = 0; i < ordered.size(); i++) {
            ExamQuestion eq = new ExamQuestion();
            eq.examId = exam.id;
            eq.position = i;
            eq.displayNumber = exam.mode == Exam.Mode.TEST ? ordered.get(i).number : firstNumber + i;
            eq.questionId = ordered.get(i).id;
            examQuestions.save(eq);
        }
        exams.flush();
        return ExamSummary.of(exams.findById(exam.id).orElseThrow());
    }

    /** Test numbers per book name, both in order. */
    private Map<String, List<Integer>> numbersByBook(List<TestSet> chosen) {
        Map<Long, String> names = books.findAllById(chosen.stream().map(t -> t.bookId).distinct().toList())
                .stream().collect(Collectors.toMap(b -> b.id, b -> b.name));
        Map<String, List<Integer>> result = new LinkedHashMap<>();
        chosen.stream().sorted(Comparator.<TestSet, Long>comparing(t -> t.bookId).thenComparing(t -> t.number))
                .forEach(t -> result.computeIfAbsent(names.get(t.bookId), k -> new ArrayList<>()).add(t.number));
        return result;
    }

    /** "Book A - Test 4 + Book B - Test 1-3, 7" and the suffix; the tests are shortened if the column is too small. */
    static String title(Map<String, List<Integer>> numbersByBook, String suffix) {
        String chosen = numbersByBook.entrySet().stream()
                .map(e -> e.getKey() + " - Test " + ranges(e.getValue()))
                .collect(Collectors.joining(" + "));
        int room = MAX_TITLE - suffix.length();
        return (chosen.length() <= room ? chosen : chosen.substring(0, room - 1) + "…") + suffix;
    }

    /** Sorted numbers, with three or more in a row written as a range: "1-3, 7, 8". */
    private static String ranges(List<Integer> sorted) {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < sorted.size();) {
            int end = i;
            while (end + 1 < sorted.size() && sorted.get(end + 1) == sorted.get(end) + 1) {
                end++;
            }
            if (end - i >= 2) {
                parts.add(sorted.get(i) + "-" + sorted.get(end));
                i = end + 1;
            } else {
                parts.add(String.valueOf(sorted.get(i)));
                i++;
            }
        }
        return String.join(", ", parts);
    }

    // ---- Mistakes ----

    @Transactional(readOnly = true)
    public Mistakes mistakes(Session viewer) {
        Map<Long, Integer> open = openMistakes(answersOf(viewer));
        Map<Integer, Integer> perPart = new TreeMap<>();
        open.values().forEach(part -> perPart.merge(part, 1, Integer::sum));
        return new Mistakes(open.size(), perPart);
    }

    private List<Object[]> answersOf(Session viewer) {
        return viewer.userId() == null
                ? examQuestions.answersOfConfigAccounts()
                : examQuestions.answersOfUser(viewer.userId());
    }

    /**
     * Questions whose latest answer was wrong ({question id, part}), the longest-standing mistake first. Answering
     * correctly once clears a question; skipping it changes nothing.
     *
     * @param answers rows of {@link ExamQuestionRepository#answersOfUser}, oldest first
     */
    static Map<Long, Integer> openMistakes(List<Object[]> answers) {
        Map<Long, Integer> open = new LinkedHashMap<>();
        for (Object[] row : answers) {
            Long questionId = (Long) row[0];
            open.remove(questionId); // a repeated mistake moves to the end
            if (!row[2].equals(row[3])) {
                open.put(questionId, (Integer) row[1]);
            }
        }
        return open;
    }

    private static List<ExamGenerator.Candidate> oldestMistakesFirst(List<ExamGenerator.Candidate> pool,
            List<Question> qs, Map<Long, Integer> mistakes) {
        Map<Long, Long> groupOfQuestion = qs.stream().collect(Collectors.toMap(q -> q.id, q -> q.groupId));
        Map<Long, ExamGenerator.Candidate> byGroup = pool.stream()
                .collect(Collectors.toMap(ExamGenerator.Candidate::groupId, Function.identity()));
        return mistakes.keySet().stream().map(groupOfQuestion::get).filter(Objects::nonNull).distinct()
                .map(byGroup::get).toList();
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
}
