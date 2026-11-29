package com.toeicpractice.web;

import java.util.List;
import java.util.Objects;

import org.springframework.web.bind.annotation.*;

import com.toeicpractice.auth.AccountService;
import com.toeicpractice.auth.AuthInterceptor;
import com.toeicpractice.auth.AuthService;
import com.toeicpractice.auth.AuthService.Session;
import com.toeicpractice.auth.Role;
import com.toeicpractice.exam.ExamService;

/**
 * The admin's management of registered accounts: list, profile with study journal, lock, admin rights, password
 * reset. Admin-only through ApiAccess's default.
 */
@RestController
@RequestMapping("/api/admin/learners")
public class LearnerAdminController {

    private final AccountService accounts;
    private final AuthService auth;
    private final ExamService exams;

    public LearnerAdminController(AccountService accounts, AuthService auth, ExamService exams) {
        this.accounts = accounts;
        this.auth = auth;
        this.exams = exams;
    }

    public record LearnerDetail(AccountService.LearnerSummary learner, ExamService.Journal journal) {
    }

    public record LockInput(boolean locked) {
    }

    public record RoleInput(Role role) {
    }

    public record PasswordInput(String newPassword) {
    }

    @GetMapping
    public List<AccountService.LearnerSummary> list() {
        return accounts.list();
    }

    @GetMapping("/{id}")
    public LearnerDetail detail(@PathVariable Long id) {
        return new LearnerDetail(accounts.get(id), exams.journal(id));
    }

    /** Locking also logs the account out on every device. */
    @PutMapping("/{id}/lock")
    public AccountService.LearnerSummary lock(@PathVariable Long id, @RequestBody LockInput in,
            @RequestAttribute(AuthInterceptor.SESSION) Session viewer) {
        notSelf(id, viewer, "Không thể tự khóa tài khoản của mình");
        AccountService.LearnerSummary s = accounts.setLocked(id, in.locked());
        if (in.locked()) {
            auth.endSessionsOf(id);
        }
        return s;
    }

    /** Grants or removes admin rights; the account's open sessions switch role immediately. */
    @PutMapping("/{id}/role")
    public AccountService.LearnerSummary role(@PathVariable Long id, @RequestBody RoleInput in,
            @RequestAttribute(AuthInterceptor.SESSION) Session viewer) {
        notSelf(id, viewer, "Không thể tự đổi quyền của chính mình");
        AccountService.LearnerSummary s = accounts.setRole(id, in.role());
        auth.applyRole(id, s.role());
        return s;
    }

    /** For a learner who forgot their password; they are logged out everywhere. */
    @PutMapping("/{id}/password")
    public void resetPassword(@PathVariable Long id, @RequestBody PasswordInput in) {
        auth.resetPassword(id, in.newPassword());
    }

    /** A registered admin must not lock themselves out or drop their own rights by mistake. */
    private static void notSelf(Long id, Session viewer, String message) {
        if (Objects.equals(id, viewer.userId())) {
            throw new ApiException(400, message);
        }
    }
}
