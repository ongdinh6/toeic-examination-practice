package com.toeicpractice.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.toeicpractice.config.AppProperties;
import com.toeicpractice.web.ApiException;

/**
 * Login for the two accounts in the config: the admin ({@code app.admin.*}) and the shared learner account
 * ({@code app.learner.*}). Sessions are random tokens kept in memory, so restarting the backend logs everyone out.
 */
@Service
public class AuthService {

    public static final Duration SESSION_TTL = Duration.ofDays(7);
    /** After this many wrong passwords in a row, logins are refused for {@link #LOCKOUT}. */
    static final int MAX_FAILURES = 5;
    static final Duration LOCKOUT = Duration.ofMinutes(1);

    private final AppProperties props;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private int failures;
    private Instant lockedUntil = Instant.EPOCH;

    public record Session(String username, Role role, Instant expiresAt) {
    }

    @Autowired
    public AuthService(AppProperties props) {
        this(props, Clock.systemUTC());
    }

    AuthService(AppProperties props, Clock clock) {
        this.props = props;
        this.clock = clock;
    }

    /** Returns a new session token, or throws 401/429/503 with a message for the user. */
    public synchronized String login(String username, String password) {
        AppProperties.Admin admin = props.admin();
        AppProperties.Learner learner = props.learner();
        boolean adminSet = admin != null && !isBlank(admin.password());
        boolean learnerSet = learner != null && !isBlank(learner.password());
        if (!adminSet && !learnerSet) {
            throw new ApiException(503, "Chưa cấu hình tài khoản. Đặt app.admin.password (và app.learner.password "
                    + "cho tài khoản luyện đề) trong application-local.properties rồi khởi động lại backend.");
        }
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
        if (!isAdmin && !isLearner) {
            if (++failures >= MAX_FAILURES) {
                failures = 0;
                lockedUntil = now.plus(LOCKOUT);
            }
            throw new ApiException(401, "Sai tên đăng nhập hoặc mật khẩu");
        }
        failures = 0;
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sessions.put(token, isAdmin
                ? new Session(adminUser, Role.ADMIN, now.plus(SESSION_TTL))
                : new Session(learnerUser, Role.LEARNER, now.plus(SESSION_TTL)));
        return token;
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
