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
 * Login for the single admin account configured in {@code app.admin.*}. Sessions are random
 * tokens kept in memory, so restarting the backend logs everyone out.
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

    public record Session(String username, Instant expiresAt) {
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
        if (admin == null || isBlank(admin.password())) {
            throw new ApiException(503, "Chưa cấu hình tài khoản quản trị. Đặt app.admin.username và "
                    + "app.admin.password trong application-local.properties rồi khởi động lại backend.");
        }
        Instant now = clock.instant();
        if (now.isBefore(lockedUntil)) {
            throw new ApiException(429, "Sai mật khẩu quá nhiều lần. Thử lại sau 1 phút.");
        }
        String expectedUser = isBlank(admin.username()) ? "admin" : admin.username();
        boolean ok = constantTimeEquals(expectedUser, username) & constantTimeEquals(admin.password(), password);
        if (!ok) {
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
        sessions.put(token, new Session(expectedUser, now.plus(SESSION_TTL)));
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

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
