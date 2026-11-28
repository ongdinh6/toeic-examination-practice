package com.toeicpractice.importing;

import java.nio.file.Files;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.toeicpractice.importing.ExtractionModels.AnswerEntry;
import com.toeicpractice.importing.ExtractionModels.ExtractedAnswers;
import com.toeicpractice.importing.ExtractionModels.ExtractedPart;
import com.toeicpractice.importing.ExtractionModels.ExtractedGroup;
import com.toeicpractice.importing.ExtractionModels.ExtractedQuestion;
import com.toeicpractice.llm.LlmClient;
import com.toeicpractice.domain.ImportJob;
import com.toeicpractice.domain.Question;
import com.toeicpractice.domain.QuestionGroup;
import com.toeicpractice.domain.QuestionGroup.GroupType;
import com.toeicpractice.domain.SourceFile;
import com.toeicpractice.domain.TestSet;
import com.toeicpractice.pdf.FileStorageService;
import com.toeicpractice.pdf.PdfService;
import com.toeicpractice.repo.BookRepository;
import com.toeicpractice.repo.ImportJobRepository;
import com.toeicpractice.repo.QuestionGroupRepository;
import com.toeicpractice.repo.QuestionRepository;
import com.toeicpractice.repo.SourceFileRepository;
import com.toeicpractice.repo.TestSetRepository;
import com.toeicpractice.web.ApiException;

/**
 * Imports tests from uploaded PDFs: one background job per test, run one after another.
 * A finished job leaves the test as DRAFT so it can be reviewed before it is published.
 */
@Service
public class ImportService {

    private static final Logger log = LoggerFactory.getLogger(ImportService.class);

    private final BookRepository books;
    private final TestSetRepository tests;
    private final SourceFileRepository files;
    private final ImportJobRepository jobs;
    private final QuestionGroupRepository groups;
    private final QuestionRepository questions;
    private final FileStorageService storage;
    private final PdfService pdf;
    private final TestExtractor extractor;
    private final ExecutorService executor;
    private final TransactionTemplate tx;
    private final ObjectMapper json = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public ImportService(BookRepository books, TestSetRepository tests, SourceFileRepository files,
            ImportJobRepository jobs, QuestionGroupRepository groups, QuestionRepository questions,
            FileStorageService storage, PdfService pdf, TestExtractor extractor, ExecutorService importExecutor,
            TransactionTemplate tx) {
        this.books = books;
        this.tests = tests;
        this.files = files;
        this.jobs = jobs;
        this.groups = groups;
        this.questions = questions;
        this.storage = storage;
        this.pdf = pdf;
        this.extractor = extractor;
        this.executor = importExecutor;
        this.tx = tx;
    }

    public record TestSpec(int number, int pageFrom, int pageTo, Long keyFileId, Integer keyPageFrom,
            Integer keyPageTo) {
    }

    public record ImportRequest(Long bookId, Long questionFileId, Long keyFileId, List<TestSpec> tests) {
    }

    /** Creates or updates the tests and queues one job per test. Returns the job ids. */
    @Transactional
    public List<Long> createJobs(ImportRequest req) {
        books.findById(req.bookId()).orElseThrow(() -> ApiException.notFound("bộ sách"));
        SourceFile questionFile = files.findById(req.questionFileId())
                .orElseThrow(() -> ApiException.notFound("file đề"));
        if (!questionFile.isPdf()) {
            throw new ApiException(400, "File đề phải là PDF");
        }
        if (req.tests() == null || req.tests().isEmpty()) {
            throw new ApiException(400, "Cần khai báo ít nhất một đề");
        }
        List<Long> jobIds = new ArrayList<>();
        for (TestSpec spec : req.tests()) {
            if (spec.pageFrom() < 1 || spec.pageTo() < spec.pageFrom()
                    || spec.pageTo() > questionFile.pageCount) {
                throw new ApiException(400, "Đề " + spec.number() + ": khoảng trang không hợp lệ (file có "
                        + questionFile.pageCount + " trang)");
            }
            Long keyFileId = spec.keyFileId() != null ? spec.keyFileId() : req.keyFileId();
            if (keyFileId == null) {
                throw new ApiException(400, "Đề " + spec.number() + ": thiếu file đáp án");
            }
            SourceFile keyFile = files.findById(keyFileId).orElseThrow(() -> ApiException.notFound("file đáp án"));
            if (keyFile.isPdf() && (spec.keyPageFrom() == null || spec.keyPageTo() == null)) {
                throw new ApiException(400, "Đề " + spec.number() + ": cần khoảng trang đáp án trong file PDF");
            }

            TestSet test = tests.findByBookIdAndNumber(req.bookId(), spec.number()).orElseGet(TestSet::new);
            if (test.id != null && questions.isUsedInExams(test.id)) {
                throw new ApiException(409, "Đề " + spec.number()
                        + " đã có trong bài thi đã tạo, không thể import lại");
            }
            test.bookId = req.bookId();
            test.number = spec.number();
            test.questionFileId = questionFile.id;
            test.pageFrom = spec.pageFrom();
            test.pageTo = spec.pageTo();
            test.keyFileId = keyFileId;
            test.keyPageFrom = keyFile.isPdf() ? spec.keyPageFrom() : null;
            test.keyPageTo = keyFile.isPdf() ? spec.keyPageTo() : null;
            if (test.status == null) {
                test.status = TestSet.Status.EMPTY;
            }
            tests.save(test);

            ImportJob job = new ImportJob();
            job.testId = test.id;
            job.status = ImportJob.Status.QUEUED;
            job.currentStep = "Đang chờ";
            jobIds.add(jobs.save(job).id);
        }
        return jobIds;
    }

    public void enqueue(List<Long> jobIds) {
        jobIds.forEach(id -> executor.submit(() -> run(id)));
    }

    @Transactional
    public Long retry(Long jobId) {
        ImportJob old = jobs.findById(jobId).orElseThrow(() -> ApiException.notFound("job"));
        if (old.status == ImportJob.Status.QUEUED || old.status == ImportJob.Status.RUNNING) {
            throw new ApiException(409, "Job đang chạy");
        }
        ImportJob job = new ImportJob();
        job.testId = old.testId;
        job.status = ImportJob.Status.QUEUED;
        job.currentStep = "Đang chờ";
        job.checkpoint = old.checkpoint; // only redo the parts the failed job did not finish
        return jobs.save(job).id;
    }

    /** Retries every test whose most recent job failed. Returns the new job ids. */
    @Transactional
    public List<Long> retryAllFailed() {
        Map<Long, ImportJob> latestByTest = new HashMap<>();
        for (ImportJob j : jobs.findTop100ByOrderByIdDesc()) {
            latestByTest.putIfAbsent(j.testId, j);
        }
        List<Long> ids = new ArrayList<>();
        for (ImportJob j : latestByTest.values()) {
            if (j.status == ImportJob.Status.FAILED) {
                ids.add(retry(j.id));
            }
        }
        ids.sort(null);
        return ids;
    }

    /** Parts extracted so far (keyed by part number) and the answer key, if already read. */
    record Checkpoint(Map<Integer, ExtractedPart> parts, ExtractedAnswers answers) {
    }

    private Checkpoint readCheckpoint(ImportJob job) {
        if (job.checkpoint == null) {
            return new Checkpoint(new HashMap<>(), null);
        }
        try {
            Checkpoint c = json.readValue(job.checkpoint, Checkpoint.class);
            return new Checkpoint(c.parts() == null ? new HashMap<>() : new HashMap<>(c.parts()), c.answers());
        } catch (Exception e) {
            log.warn("Ignoring unreadable checkpoint of job {}", job.id, e);
            return new Checkpoint(new HashMap<>(), null);
        }
    }

    private void saveCheckpoint(ImportJob job, Checkpoint checkpoint, LlmClient.Usage usage) {
        try {
            job.checkpoint = json.writeValueAsString(checkpoint);
        } catch (Exception e) {
            throw new IllegalStateException("Không lưu được checkpoint", e);
        }
        addUsage(job, usage);
    }

    /** Jobs interrupted by a restart: queued ones run again, running ones are marked failed. */
    @EventListener(ApplicationReadyEvent.class)
    public void resumeAfterRestart() {
        List<Long> requeue = new ArrayList<>();
        for (ImportJob job : jobs.findByStatusIn(List.of(ImportJob.Status.QUEUED, ImportJob.Status.RUNNING))) {
            if (job.status == ImportJob.Status.QUEUED) {
                requeue.add(job.id);
            } else {
                job.status = ImportJob.Status.FAILED;
                job.error = "Bị gián đoạn do backend khởi động lại. Bấm 'Chạy lại'.";
                job.finishedAt = Instant.now();
                jobs.save(job);
            }
        }
        enqueue(requeue);
    }

    private void run(Long jobId) {
        ImportJob job = jobs.findById(jobId).orElse(null);
        if (job == null || job.status != ImportJob.Status.QUEUED) {
            return;
        }
        job.status = ImportJob.Status.RUNNING;
        job.startedAt = Instant.now();
        step(job, "Đang tách trang PDF");
        try {
            TestSet test = tests.findById(job.testId).orElseThrow();
            SourceFile questionFile = files.findById(test.questionFileId).orElseThrow();
            SourceFile keyFile = files.findById(test.keyFileId).orElseThrow();

            Checkpoint checkpoint = readCheckpoint(job);
            byte[] testPdf = pdf.extractPages(storage.pathOf(questionFile), test.pageFrom, test.pageTo);
            List<TestExtractor.ParsedGroup> extracted = extractor.extractQuestions(testPdf, checkpoint.parts(),
                    label -> step(job, label),
                    (part, result) -> {
                        checkpoint.parts().put(part, result.value());
                        saveCheckpoint(job, checkpoint, result.usage());
                    });

            ExtractedAnswers answers = checkpoint.answers();
            if (answers == null) {
                step(job, "Đang đọc đáp án");
                LlmClient.Input keyContent = keyFile.isPdf()
                        ? LlmClient.Input.pdf(pdf.extractPages(storage.pathOf(keyFile), test.keyPageFrom, test.keyPageTo))
                        : new LlmClient.Input(Files.readAllBytes(storage.pathOf(keyFile)), keyFile.mimeType);
                var result = extractor.extractAnswers(keyContent, test.number);
                answers = result.value();
                saveCheckpoint(job, new Checkpoint(checkpoint.parts(), answers), result.usage());
            }

            step(job, "Đang lưu vào ngân hàng câu hỏi");
            Map<Integer, String> answerByNumber = new HashMap<>();
            for (AnswerEntry a : answers.answers()) {
                String letter = normalizeLetter(a.answer());
                if (letter != null) {
                    answerByNumber.put(a.number(), letter);
                }
            }
            tx.executeWithoutResult(s -> saveGroups(test, extracted, answerByNumber));

            job.status = ImportJob.Status.SUCCEEDED;
            job.currentStep = "Xong";
            job.finishedAt = Instant.now();
            jobs.save(job);
        } catch (Exception e) {
            log.error("Import job {} failed", jobId, e);
            job.status = ImportJob.Status.FAILED;
            job.error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            job.finishedAt = Instant.now();
            jobs.save(job);
        }
    }

    private void saveGroups(TestSet test, List<TestExtractor.ParsedGroup> parsed, Map<Integer, String> answers) {
        if (questions.isUsedInExams(test.id)) {
            throw new IllegalStateException("Đề đã có trong bài thi, không thể ghi đè");
        }
        groups.deleteByTestId(test.id);
        groups.flush();

        Map<Integer, Integer> ordinalByPart = new HashMap<>();
        for (TestExtractor.ParsedGroup pg : parsed) {
            ExtractedGroup g = pg.group();
            if (g.questions() == null || g.questions().isEmpty()) {
                continue;
            }
            QuestionGroup group = new QuestionGroup();
            group.testId = test.id;
            group.part = pg.part();
            group.groupType = groupType(pg.part(), g);
            group.ordinal = ordinalByPart.merge(pg.part(), 1, Integer::sum);
            group.title = blankToNull(g.title());
            group.passage = blankToNull(g.passage());
            group.sourcePages = g.pages() == null ? null : g.pages().stream()
                    .map(p -> String.valueOf(test.pageFrom + p - 1))
                    .collect(Collectors.joining(","));
            groups.save(group);

            for (ExtractedQuestion eq : g.questions()) {
                Question q = new Question();
                q.groupId = group.id;
                q.number = eq.number();
                q.prompt = eq.prompt() == null ? "" : eq.prompt().trim();
                q.optionA = eq.optionA();
                q.optionB = eq.optionB();
                q.optionC = eq.optionC();
                q.optionD = eq.optionD();
                q.answer = answers.get(eq.number());
                questions.save(q);
            }
        }
        test.status = TestSet.Status.DRAFT;
        tests.save(test);
    }

    static GroupType groupType(int part, ExtractedGroup g) {
        if (part == 5) {
            return GroupType.SINGLE;
        }
        if (part == 6) {
            return GroupType.PASSAGE;
        }
        try {
            GroupType t = GroupType.valueOf(g.groupType().trim().toUpperCase(Locale.ROOT));
            return t == GroupType.SINGLE ? GroupType.PASSAGE : t;
        } catch (RuntimeException e) {
            // Standard TOEIC numbering: 176-185 double passages, 186-200 triple passages
            int first = g.questions().get(0).number();
            return first >= 186 ? GroupType.TRIPLE : first >= 176 ? GroupType.DOUBLE : GroupType.PASSAGE;
        }
    }

    public static String normalizeLetter(String s) {
        if (s == null) {
            return null;
        }
        String t = s.replaceAll("[^A-Da-d]", "").toUpperCase(Locale.ROOT);
        return t.length() == 1 ? t : null;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private void step(ImportJob job, String label) {
        job.currentStep = label;
        jobs.save(job);
    }

    private void addUsage(ImportJob job, LlmClient.Usage u) {
        job.inputTokens += u.inputTokens();
        job.outputTokens += u.outputTokens();
        job.cacheReadTokens += u.cacheReadTokens();
        job.cacheWriteTokens += u.cacheWriteTokens();
        jobs.save(job);
    }
}
