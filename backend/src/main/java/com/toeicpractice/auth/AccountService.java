package com.toeicpractice.auth;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.toeicpractice.domain.AppUser;
import com.toeicpractice.domain.Exam;
import com.toeicpractice.repo.AppUserRepository;
import com.toeicpractice.repo.ExamRepository;
import com.toeicpractice.web.ApiException;

/** Registered learners in the database: lookup for login, and the admin's list with study statistics. */
@Service
public class AccountService implements LearnerAccounts {

    private final AppUserRepository users;
    private final ExamRepository exams;

    public AccountService(AppUserRepository users, ExamRepository exams) {
        this.users = users;
        this.exams = exams;
    }

    /**
     * One row of the admin's learner list. {@code averagePercent} is over all submitted exams (correct answers /
     * questions), {@code null} before the first submission.
     */
    public record LearnerSummary(Long id, String username, Role role, String avatar, boolean locked,
            Instant createdAt, Instant lastLoginAt,
            int examCount, int submittedCount, Integer averagePercent, Instant lastExamAt) {
    }

    // ---- LearnerAccounts ----

    @Override
    @Transactional(readOnly = true)
    public Optional<Account> find(String username) {
        return users.findByUsername(username).map(AccountService::account);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean exists(String username) {
        return users.existsByUsername(username);
    }

    @Override
    @Transactional
    public Account create(String username, String passwordHash, String avatar) {
        AppUser u = new AppUser();
        u.username = username;
        u.passwordHash = passwordHash;
        u.avatar = avatar;
        try {
            return account(users.saveAndFlush(u));
        } catch (DataIntegrityViolationException e) {
            throw new UsernameTakenException(List.of());
        }
    }

    @Override
    @Transactional
    public void recordLogin(long id, Instant at) {
        users.findById(id).ifPresent(u -> u.lastLoginAt = at);
    }

    private static Account account(AppUser u) {
        return new Account(u.id, u.username, u.passwordHash, u.locked, role(u), avatar(u));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Account> findById(long id) {
        return users.findById(id).map(AccountService::account);
    }

    @Override
    @Transactional
    public void updatePassword(long id, String passwordHash) {
        user(id).passwordHash = passwordHash;
    }

    private static Role role(AppUser u) {
        return "ADMIN".equals(u.role) ? Role.ADMIN : Role.LEARNER;
    }

    private static String avatar(AppUser u) {
        return Avatars.isValid(u.avatar) ? u.avatar : Avatars.forName(u.username);
    }

    private AppUser user(Long id) {
        return users.findById(id).orElseThrow(() -> ApiException.notFound("tài khoản"));
    }

    /** The account's own icon choice. */
    @Transactional
    public void setAvatar(long id, String avatar) {
        if (!Avatars.isValid(avatar)) {
            throw new ApiException(400, "Biểu tượng không hợp lệ");
        }
        user(id).avatar = avatar;
    }

    /** The admin grants or removes admin rights. */
    @Transactional
    public LearnerSummary setRole(Long id, Role role) {
        if (role == null) {
            throw new ApiException(400, "Chưa chọn quyền");
        }
        user(id).role = role.name();
        return get(id);
    }

    // ---- Admin ----

    @Transactional(readOnly = true)
    public List<LearnerSummary> list() {
        Map<Long, List<Exam>> examsByUser = exams.findByUserIdIsNotNull().stream()
                .collect(Collectors.groupingBy(e -> e.userId));
        return users.findAllByOrderByCreatedAtDesc().stream()
                .map(u -> summary(u, examsByUser.getOrDefault(u.id, List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public LearnerSummary get(Long id) {
        AppUser u = users.findById(id).orElseThrow(() -> ApiException.notFound("học viên"));
        return summary(u, exams.findByUserIdOrderByIdDesc(id));
    }

    @Transactional
    public LearnerSummary setLocked(Long id, boolean locked) {
        AppUser u = users.findById(id).orElseThrow(() -> ApiException.notFound("học viên"));
        u.locked = locked;
        return get(id);
    }

    static LearnerSummary summary(AppUser u, List<Exam> userExams) {
        List<Exam> submitted = userExams.stream().filter(e -> e.status == Exam.Status.SUBMITTED).toList();
        int correct = submitted.stream().mapToInt(e -> e.correctCount == null ? 0 : e.correctCount).sum();
        int total = submitted.stream().mapToInt(e -> e.totalCount).sum();
        Instant last = userExams.stream().map(e -> e.createdAt).max(Instant::compareTo).orElse(null);
        return new LearnerSummary(u.id, u.username, role(u), avatar(u), u.locked, u.createdAt, u.lastLoginAt,
                userExams.size(),
                submitted.size(), total == 0 ? null : Math.round(100f * correct / total), last);
    }
}
