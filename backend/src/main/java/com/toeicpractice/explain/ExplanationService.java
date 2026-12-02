package com.toeicpractice.explain;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.toeicpractice.domain.Question;
import com.toeicpractice.domain.QuestionGroup;
import com.toeicpractice.domain.TestSet;
import com.toeicpractice.llm.LlmClient;
import com.toeicpractice.repo.BookRepository;
import com.toeicpractice.repo.QuestionGroupRepository;
import com.toeicpractice.repo.QuestionRepository;
import com.toeicpractice.repo.TestSetRepository;
import com.toeicpractice.web.ApiException;

/**
 * Writes the Vietnamese explanations of published tests into {@code question.explanation} ahead of time, many
 * questions per model call, so learners read them from the database and never wait for (or spend) an AI request.
 * Every finished batch is saved at once: after a quota error or a restart, starting again only does what is missing.
 */
@Service
public class ExplanationService {

    private static final Logger log = LoggerFactory.getLogger(ExplanationService.class);

    static final String SYSTEM_PROMPT = """
            Bạn là giáo viên luyện thi TOEIC cho người Việt. Với mỗi câu hỏi được cho (kèm đáp án đúng), viết một \
            giải thích ngắn gọn, rõ ràng bằng tiếng Việt, dùng Markdown, gồm bốn mục gạch đầu dòng:
            - **Dịch:** nghĩa của câu hỏi / câu cần điền.
            - **Đáp án (X):** vì sao đúng - chỉ ra từ khóa, ngữ pháp hoặc câu trong đoạn văn làm căn cứ (trích ngắn \
            nguyên văn tiếng Anh).
            - **Các phương án khác:** vì sao từng phương án còn lại sai.
            - **Từ vựng:** 2-4 từ đáng nhớ kèm nghĩa.
            Mỗi giải thích không quá 180 từ và phải tự đọc hiểu được, không nhắc đến câu khác.
            Không viết số thứ tự câu hay ký hiệu như [[131]] trong giải thích, vì câu được đánh số lại khi vào bài \
            thi; hãy gọi là "câu này" hoặc "chỗ trống".""";

    public record Explanations(List<Explanation> explanations) {
    }

    public record Explanation(
            @JsonPropertyDescription("The number in [id ...] in front of the question")
            int id,
            @JsonPropertyDescription("The explanation in Vietnamese, as Markdown")
            String explanation) {
    }

    /** {@code current}: the test being worked on; {@code waiting}: tests queued after it. */
    public record Status(boolean running, String current, int waiting, String error) {
    }

    private final TestSetRepository tests;
    private final BookRepository books;
    private final QuestionGroupRepository groups;
    private final QuestionRepository questions;
    private final LlmClient llm;
    private final ExecutorService executor;

    // Guarded by "this". Lost on restart on purpose: what is missing is always read from the database.
    private final Set<Long> queued = new LinkedHashSet<>();
    private Long currentTest;
    private String currentLabel;
    private String error;

    public ExplanationService(TestSetRepository tests, BookRepository books, QuestionGroupRepository groups,
            QuestionRepository questions, LlmClient llm, ExecutorService importExecutor) {
        this.tests = tests;
        this.books = books;
        this.groups = groups;
        this.questions = questions;
        this.llm = llm;
        this.executor = importExecutor;
    }

    public synchronized Status status() {
        return new Status(currentTest != null || !queued.isEmpty(), currentLabel, queued.size(), error);
    }

    /**
     * Queues every published test that still has questions without an explanation. One task per test on the import
     * worker, so imports and explanations share the model's rate limit and take turns.
     */
    public Status start() {
        List<Long> todo = tests.findByStatus(TestSet.Status.PUBLISHED).stream()
                .sorted(Comparator.comparing((TestSet t) -> t.bookId).thenComparing(t -> t.number))
                .map(t -> t.id)
                .filter(id -> !batches(id).isEmpty())
                .toList();
        synchronized (this) {
            error = null;
            for (Long id : todo) {
                if (!id.equals(currentTest) && queued.add(id)) {
                    executor.submit(() -> run(id));
                }
            }
            return status();
        }
    }

    private void run(Long testId) {
        synchronized (this) {
            if (!queued.remove(testId)) {
                return; // an earlier test failed and cleared the queue
            }
            currentTest = testId;
        }
        try {
            TestSet test = tests.findById(testId).orElseThrow();
            String name = books.findById(test.bookId).orElseThrow().name + " – Test " + test.number;
            List<List<ExplanationBatches.Item>> batches = batches(testId);
            for (int i = 0; i < batches.size(); i++) {
                setLabel(name + " (phần " + (i + 1) + "/" + batches.size() + ")");
                explain(batches.get(i));
            }
        } catch (Exception e) {
            log.error("Explaining test {} failed", testId, e);
            synchronized (this) {
                // Nearly always the daily quota: the other tests would fail the same way.
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                queued.clear();
            }
        } finally {
            synchronized (this) {
                currentTest = null;
                currentLabel = null;
            }
        }
    }

    private void explain(List<ExplanationBatches.Item> batch) {
        Map<Long, Question> asked = new HashMap<>();
        batch.forEach(item -> item.questions().forEach(q -> asked.put(q.id, q)));
        Explanations reply = llm.extract(SYSTEM_PROMPT, List.of(), ExplanationBatches.prompt(batch), Explanations.class)
                .value();
        int saved = 0;
        for (Explanation e : reply.explanations() == null ? List.<Explanation>of() : reply.explanations()) {
            Question q = asked.remove((long) e.id());
            if (q != null && e.explanation() != null && !e.explanation().isBlank()) {
                saved += questions.saveExplanationIfMissing(q.id, e.explanation().trim(), q.answer);
            }
        }
        log.info("Saved {} explanations, {} questions without a reply", saved, asked.size());
    }

    private List<List<ExplanationBatches.Item>> batches(Long testId) {
        List<QuestionGroup> gs = groups.findByTestIdOrderByPartAscOrdinalAsc(testId);
        if (gs.isEmpty()) {
            return List.of();
        }
        return ExplanationBatches.of(gs, questions.findByGroupIdInOrderByNumber(gs.stream().map(g -> g.id).toList())
                .stream().collect(Collectors.groupingBy(q -> q.groupId)));
    }

    private synchronized void setLabel(String label) {
        currentLabel = label;
    }

    /** The admin's own wording; blank removes it, so the next run writes a new one. */
    public String update(Long questionId, String text) {
        Question q = questions.findById(questionId).orElseThrow(() -> ApiException.notFound("câu hỏi"));
        q.explanation = text == null || text.isBlank() ? null : text.trim();
        return questions.save(q).explanation;
    }
}
