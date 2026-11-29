package com.toeicpractice.web;

import java.util.List;

import org.springframework.web.bind.annotation.*;

import com.toeicpractice.auth.AccountService;
import com.toeicpractice.auth.AuthInterceptor;
import com.toeicpractice.auth.AuthService;
import com.toeicpractice.auth.AuthService.Session;
import com.toeicpractice.auth.Avatars;
import com.toeicpractice.auth.Role;
import com.toeicpractice.exam.ExamService;

import jakarta.servlet.http.HttpServletRequest;

/**
 * The logged-in account's own profile: icon, password, study journal. The config accounts (admin, shared practice
 * account) only get their name and icon: their password lives in the config, and their history is shared.
 */
@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final AccountService accounts;
    private final AuthService auth;
    private final ExamService exams;

    public ProfileController(AccountService accounts, AuthService auth, ExamService exams) {
        this.accounts = accounts;
        this.auth = auth;
        this.exams = exams;
    }

    /** {@code account} and {@code journal} are {@code null} for the config accounts. */
    public record Profile(String username, Role role, String avatar, boolean registered,
            AccountService.LearnerSummary account, ExamService.Journal journal, List<String> avatars) {
    }

    public record AvatarInput(String avatar) {
    }

    public record PasswordInput(String currentPassword, String newPassword) {
    }

    @GetMapping
    public Profile get(@RequestAttribute(AuthInterceptor.SESSION) Session viewer) {
        if (viewer.userId() == null) {
            return new Profile(viewer.username(), viewer.role(), Avatars.forName(viewer.username()), false, null, null,
                    Avatars.KEYS);
        }
        AccountService.LearnerSummary a = accounts.get(viewer.userId());
        return new Profile(a.username(), viewer.role(), a.avatar(), true, a, exams.journal(viewer.userId()),
                Avatars.KEYS);
    }

    @PutMapping("/avatar")
    public Profile avatar(@RequestBody AvatarInput in, @RequestAttribute(AuthInterceptor.SESSION) Session viewer) {
        accounts.setAvatar(registered(viewer), in.avatar());
        return get(viewer);
    }

    /** Other devices are logged out; this one stays logged in. */
    @PutMapping("/password")
    public void password(@RequestBody PasswordInput in, @RequestAttribute(AuthInterceptor.SESSION) Session viewer,
            HttpServletRequest request) {
        auth.changePassword(registered(viewer), in.currentPassword(), in.newPassword(),
                AuthInterceptor.tokenOf(request));
    }

    private static long registered(Session viewer) {
        if (viewer.userId() == null) {
            throw new ApiException(400, "Tài khoản này nằm trong cấu hình máy chủ: đổi mật khẩu bằng biến môi trường "
                    + "(ADMIN_PASSWORD / LEARNER_PASSWORD) rồi khởi động lại.");
        }
        return viewer.userId();
    }
}
