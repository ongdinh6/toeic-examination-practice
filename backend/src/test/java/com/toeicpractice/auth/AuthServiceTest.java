package com.toeicpractice.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import com.toeicpractice.config.AppProperties;
import com.toeicpractice.web.ApiException;

class AuthServiceTest {

    /** A clock the test can move forward. */
    static class TestClock extends Clock {
        Instant now = Instant.parse("2026-11-28T00:00:00Z");

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    }

    private static AppProperties props(String user, String password) {
        return new AppProperties("storage", null, null, null, new AppProperties.Admin(user, password),
                new AppProperties.Learner("hocvien", "luyende"), null);
    }

    private final TestClock clock = new TestClock();
    private final AuthService auth = new AuthService(props("dinh", "s3cret"), clock);

    @Test
    void correctPasswordGivesASession() {
        String token = auth.login("dinh", "s3cret");
        assertEquals("dinh", auth.session(token).orElseThrow().username());
        assertEquals(Role.ADMIN, auth.session(token).orElseThrow().role());
    }

    @Test
    void sharedLearnerAccountGetsTheLearnerRole() {
        AuthService.Session s = auth.session(auth.login("hocvien", "luyende")).orElseThrow();
        assertEquals("hocvien", s.username());
        assertEquals(Role.LEARNER, s.role());
        // the learner password does not open the admin account, nor the other way round
        assertThrows(ApiException.class, () -> auth.login("dinh", "luyende"));
        assertThrows(ApiException.class, () -> auth.login("hocvien", "s3cret"));
    }

    @Test
    void learnerCanLogInWithoutAnAdminPassword() {
        AuthService learnerOnly = new AuthService(props("admin", ""), clock);
        assertEquals(Role.LEARNER, learnerOnly.session(learnerOnly.login("hocvien", "luyende")).orElseThrow().role());
        assertThrows(ApiException.class, () -> learnerOnly.login("admin", ""));
    }

    @Test
    void wrongPasswordIsRejected() {
        ApiException e = assertThrows(ApiException.class, () -> auth.login("dinh", "nope"));
        assertEquals(401, e.status());
        assertThrows(ApiException.class, () -> auth.login("other", "s3cret"));
    }

    @Test
    void sessionExpiresAndLogoutEndsIt() {
        String token = auth.login("dinh", "s3cret");
        clock.now = clock.now.plus(AuthService.SESSION_TTL).plusSeconds(1);
        assertFalse(auth.session(token).isPresent());

        String other = auth.login("dinh", "s3cret");
        auth.logout(other);
        assertFalse(auth.session(other).isPresent());
        assertFalse(auth.session("forged").isPresent());
        assertFalse(auth.session(null).isPresent());
    }

    @Test
    void tooManyFailuresLockLoginsBriefly() {
        for (int i = 0; i < AuthService.MAX_FAILURES; i++) {
            assertThrows(ApiException.class, () -> auth.login("dinh", "nope"));
        }
        ApiException locked = assertThrows(ApiException.class, () -> auth.login("dinh", "s3cret"));
        assertEquals(429, locked.status());

        clock.now = clock.now.plus(AuthService.LOCKOUT).plus(Duration.ofSeconds(1));
        assertTrue(auth.session(auth.login("dinh", "s3cret")).isPresent());
    }

    @Test
    void missingPasswordConfigIsReported() {
        AuthService unconfigured = new AuthService(new AppProperties("storage", null, null, null,
                new AppProperties.Admin("admin", ""), new AppProperties.Learner("hocvien", ""), null), clock);
        assertEquals(503, assertThrows(ApiException.class, () -> unconfigured.login("admin", "")).status());
    }
}
