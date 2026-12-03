package com.toeicpractice.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.toeicpractice.config.AppProperties;
import com.toeicpractice.web.ApiException;

/**
 * Login for the accounts in the config — the admin ({@code app.admin.*}) and the shared practice account
 * ({@code app.learner.*}) — and for learners who registered themselves ({@link LearnerAccounts}). Sessions are random
 * tokens kept in memory, so restarting the backend logs everyone out.
 */
@Service
public class AuthService {

    public static final Duration SESSION_TTL = Duration.ofDays(7);
    /** After this many wrong passwords in a row, logins are refused for {@link #LOCKOUT}. */
    static final int MAX_FAILURES = 5;
    static final Duration LOCKOUT = Duration.ofMinutes(1);
    /** Sign-ups allowed per hour for the whole site, so a script cannot fill the database. */
    static final int REGISTRATIONS_PER_HOUR = 20;
    /** What the admin's reset sets; the learner changes it in their profile. Shown by the frontend's dialog too. */
    static final String RESET_PASSWORD = "000000";

    private final AppProperties props;
    private final LearnerAccounts accounts;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final Deque<Instant> recentRegistrations = new ArrayDeque<>();
    private int failures;
    private Instant lockedUntil = Instant.EPOCH;

    /** {@code userId} is the registered learner, or {@code null} for the accounts in the config. */
    public record Session(String username, Role role, Long userId, Instant expiresAt) {
    }

    public record UsernameCheck(String username, boolean available, String message, List<String> suggestions) {
    }

    @Autowired
    public AuthService(AppProperties props, LearnerAccounts accounts) {
        this(props, accounts, Clock.systemUTC());
    }

    AuthService(AppProperties props, LearnerAccounts accounts, Clock clock) {
        this.props = props;
        this.accounts = accounts;
        this.clock = clock;
    }

    /** Returns a new session token, or throws 401/403/429/503 with a message for the user. */
    public synchronized String login(String username, String password) {
        AppProperties.Admin admin = props.admin();
        AppProperties.Learner learner = props.learner();
        boolean adminSet = admin != null && !isBlank(admin.password());
        boolean learnerSet = learner != null && !isBlank(learner.password());
        Instant now = clock.instant();
        if (now.isBefore(lockedUntil)) {
            throw new ApiException(429, "Sai mật khẩu quá nhiều lần. Thử lại sau 1 phút.");
        }
        String adminUser = adminSet ? orDefault(admin.username(), "admin") : null;
        String learnerUser = learnerSet ? orDefault(learner.username(), "hocvien") : null;
        // Both accounts are always compared (non-short-circuit &), so timing does not tell which one matched.
        boolean isAdmin = adminSet & constantTimeEquals(adminUser, username)
                & constantTimeEquals(adminSet ? admin.password() : null, password);
        boolean isLearner = learnerSet & constantTimeEquals(learnerUser, username)
                & constantTimeEquals(learnerSet ? learner.password() : null, password);
        if (isAdmin) {
            return newSession(new Session(adminUser, Role.ADMIN, null, now.plus(SESSION_TTL)));
        }
        if (isLearner) {
            return newSession(new Session(learnerUser, Role.LEARNER, null, now.plus(SESSION_TTL)));
        }
        Optional<LearnerAccounts.Account> account = accounts.find(UsernamePolicy.normalize(username));
        if (account.isPresent() && PasswordHasher.matches(password, account.get().passwordHash())) {
            LearnerAccounts.Account a = account.get();
            failures = 0;
            // Only told after the right password, so a locked account's name is not confirmed to strangers.
            if (a.locked()) {
                throw new ApiException(403, "Tài khoản đã bị khóa. Liên hệ quản trị viên để mở lại.");
            }
            accounts.recordLogin(a.id(), now);
            return newSession(new Session(a.username(), a.role(), a.id(), now.plus(SESSION_TTL)));
        }
        if (!adminSet && !learnerSet && account.isEmpty()) {
            throw new ApiException(503, "Chưa cấu hình tài khoản. Đặt app.admin.password (và app.learner.password "
                    + "cho tài khoản luyện đề) trong application-local.properties rồi khởi động lại backend.");
        }
        if (++failures >= MAX_FAILURES) {
            failures = 0;
            lockedUntil = now.plus(LOCKOUT);
        }
        throw new ApiException(401, "Sai tên đăng nhập hoặc mật khẩu");
    }

    /** Whether a name can be registered, with alternatives when it cannot. */
    public UsernameCheck checkUsername(String raw) {
        String username = UsernamePolicy.normalize(raw);
        String problem = UsernamePolicy.problem(username);
        if (problem != null) {
            return new UsernameCheck(username, false, problem, suggestions(username));
        }
        if (isTaken(username)) {
            return new UsernameCheck(username, false, "Tên đăng nhập đã có người dùng", suggestions(username));
        }
        return new UsernameCheck(username, true, null, List.of());
    }

    /** Creates a learner account and logs it in; returns the session token. */
    public synchronized String register(String rawUsername, String password) {
        String username = UsernamePolicy.normalize(rawUsername);
        String problem = UsernamePolicy.problem(username);
        if (problem == null) {
            problem = UsernamePolicy.passwordProblem(password);
        }
        if (problem != null) {
            throw new ApiException(400, problem);
        }
        if (isTaken(username)) {
            throw new UsernameTakenException(suggestions(username));
        }
        Instant now = clock.instant();
        while (!recentRegistrations.isEmpty() && recentRegistrations.peekFirst().isBefore(now.minus(Duration.ofHours(1)))) {
            recentRegistrations.pollFirst();
        }
        if (recentRegistrations.size() >= REGISTRATIONS_PER_HOUR) {
            throw new ApiException(429, "Đang có quá nhiều lượt đăng ký. Thử lại sau ít phút.");
        }
        LearnerAccounts.Account a;
        try {
            a = accounts.create(username, PasswordHasher.hash(password), Avatars.random(random));
        } catch (UsernameTakenException e) {
            throw new UsernameTakenException(suggestions(username)); // registered at the same moment by someone else
        }
        recentRegistrations.addLast(now);
        Instant created = clock.instant(); // after the (slow) hash, so it is not earlier than the account itself
        accounts.recordLogin(a.id(), created);
        return newSession(new Session(a.username(), Role.LEARNER, a.id(), created.plus(SESSION_TTL)));
    }

    public Optional<Session> session(String token) {
        if (token == null) {
            return Optional.empty();
        }
        Session s = sessions.get(token);
        if (s == null) {
            return Optional.empty();
        }
        if (clock.instant().isAfter(s.expiresAt())) {
            sessions.remove(token);
            return Optional.empty();
        }
        return Optional.of(s);
    }

    public void logout(String token) {
        if (token != null) {
            sessions.remove(token);
        }
    }

    /** Logs a learner out everywhere (used when the admin locks the account or resets its password). */
    public void endSessionsOf(long userId) {
        sessions.values().removeIf(s -> Objects.equals(s.userId(), userId));
    }

    /**
     * A registered account changes its own password. The current one is required, and the account's other sessions
     * (other devices) are ended; the session {@code keepToken} stays logged in.
     */
    public synchronized void changePassword(long userId, String current, String next, String keepToken) {
        LearnerAccounts.Account a = accounts.findById(userId).orElseThrow(() -> ApiException.notFound("tài khoản"));
        if (!PasswordHasher.matches(current, a.passwordHash())) {
            throw new ApiException(400, "Mật khẩu hiện tại không đúng");
        }
        String problem = UsernamePolicy.passwordProblem(next);
        if (problem != null) {
            throw new ApiException(400, problem);
        }
        if (next.equals(current)) {
            throw new ApiException(400, "Mật khẩu mới phải khác mật khẩu hiện tại");
        }
        accounts.updatePassword(userId, PasswordHasher.hash(next));
        sessions.entrySet().removeIf(e -> Objects.equals(e.getValue().userId(), userId) && !e.getKey().equals(keepToken));
    }

    /**
     * For a learner who forgot their password: sets {@link #RESET_PASSWORD} and logs them out everywhere. Refused for
     * admin accounts, because anyone could then guess their way into the admin pages.
     */
    public synchronized void resetPassword(long userId) {
        LearnerAccounts.Account a = accounts.findById(userId).orElseThrow(() -> ApiException.notFound("học viên"));
        if (a.role() == Role.ADMIN) {
            throw new ApiException(400, "Không thể đặt lại mật khẩu của tài khoản quản trị");
        }
        accounts.updatePassword(userId, PasswordHasher.hash(RESET_PASSWORD));
        endSessionsOf(userId);
    }

    /** After the admin changes an account's role, its open sessions get the new role at once. */
    public void applyRole(long userId, Role role) {
        sessions.replaceAll((token, s) -> Objects.equals(s.userId(), userId)
                ? new Session(s.username(), role, s.userId(), s.expiresAt())
                : s);
    }

    private String newSession(Session s) {
        failures = 0;
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sessions.put(token, s);
        return token;
    }

    /** Taken by a registered learner, or one of the config accounts (whether or not its password is set). */
    private boolean isTaken(String username) {
        String adminUser = props.admin() == null ? "admin" : orDefault(props.admin().username(), "admin");
        String learnerUser = props.learner() == null ? "hocvien" : orDefault(props.learner().username(), "hocvien");
        return username.equals(adminUser.toLowerCase(Locale.ROOT))
                || username.equals(learnerUser.toLowerCase(Locale.ROOT))
                || accounts.exists(username);
    }

    private List<String> suggestions(String username) {
        return UsernamePolicy.suggestions(username, this::isTaken, random,
                clock.instant().atZone(ZoneOffset.UTC).getYear());
    }

    private static boolean constantTimeEquals(String expected, String actual) {
        byte[] a = (expected == null ? "" : expected).getBytes(StandardCharsets.UTF_8);
        byte[] b = (actual == null ? "" : actual).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(a, b);
    }

    private static String orDefault(String s, String fallback) {
        return isBlank(s) ? fallback : s;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
