package com.toeicpractice.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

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

    /** In-memory stand-in for the database. */
    static class FakeAccounts implements LearnerAccounts {
        final Map<String, Account> byName = new HashMap<>();
        final Map<Long, Instant> lastLogin = new HashMap<>();

        @Override
        public Optional<Account> find(String username) {
            return Optional.ofNullable(byName.get(username));
        }

        @Override
        public boolean exists(String username) {
            return byName.containsKey(username);
        }

        @Override
        public Optional<Account> findById(long id) {
            return byName.values().stream().filter(a -> a.id() == id).findFirst();
        }

        @Override
        public Account create(String username, String passwordHash, String avatar) {
            Account a = new Account(byName.size() + 1L, username, passwordHash, false, Role.LEARNER, avatar);
            byName.put(username, a);
            return a;
        }

        @Override
        public void updatePassword(long id, String passwordHash) {
            Account a = findById(id).orElseThrow();
            byName.put(a.username(), new Account(a.id(), a.username(), passwordHash, a.locked(), a.role(), a.avatar()));
        }

        @Override
        public void recordLogin(long id, Instant at) {
            lastLogin.put(id, at);
        }

        void lock(String username) {
            Account a = byName.get(username);
            byName.put(username, new Account(a.id(), a.username(), a.passwordHash(), true, a.role(), a.avatar()));
        }

        void promote(String username) {
            Account a = byName.get(username);
            byName.put(username, new Account(a.id(), a.username(), a.passwordHash(), a.locked(), Role.ADMIN, a.avatar()));
        }
    }

    private final FakeAccounts accounts = new FakeAccounts();
    private final TestClock clock = new TestClock();
    private final AuthService auth = new AuthService(props("dinh", "s3cret"), accounts, clock);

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
        AuthService learnerOnly = new AuthService(props("admin", ""), accounts, clock);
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
    void registeredLearnerGetsOwnSessionAndCanLogInAgain() {
        AuthService.Session s = auth.session(auth.register("  Minh.Anh ", "matkhau1")).orElseThrow();
        assertEquals("minh.anh", s.username());
        assertEquals(Role.LEARNER, s.role());
        assertEquals(1L, s.userId());
        // stored hashed, never as typed
        assertFalse(accounts.byName.get("minh.anh").passwordHash().contains("matkhau1"));

        AuthService.Session again = auth.session(auth.login("MINH.ANH", "matkhau1")).orElseThrow();
        assertEquals(1L, again.userId());
        assertEquals(401, assertThrows(ApiException.class, () -> auth.login("minh.anh", "sai")).status());
    }

    @Test
    void configAccountsHaveNoUserId() {
        assertNull(auth.session(auth.login("dinh", "s3cret")).orElseThrow().userId());
        assertNull(auth.session(auth.login("hocvien", "luyende")).orElseThrow().userId());
    }

    @Test
    void takenNameIsRefusedWithFreeSuggestions() {
        auth.register("lan", "matkhau1");
        UsernameTakenException e = assertThrows(UsernameTakenException.class, () -> auth.register("Lan", "khac123"));
        assertFalse(e.suggestions().isEmpty());
        for (String s : e.suggestions()) {
            assertTrue(s.startsWith("lan"), s);
            assertTrue(auth.checkUsername(s).available(), s);
        }
        // the config accounts' names are reserved too
        assertThrows(UsernameTakenException.class, () -> auth.register("DINH", "matkhau1"));
        assertThrows(UsernameTakenException.class, () -> auth.register("hocvien", "matkhau1"));
        assertFalse(auth.checkUsername("lan").available());
        assertTrue(auth.checkUsername("lan2").available());
    }

    @Test
    void badNamesAndShortPasswordsAreRejected() {
        assertEquals(400, assertThrows(ApiException.class, () -> auth.register("ab", "matkhau1")).status());
        assertEquals(400, assertThrows(ApiException.class, () -> auth.register("có dấu", "matkhau1")).status());
        assertEquals(400, assertThrows(ApiException.class, () -> auth.register("tuan", "12345")).status());
        assertFalse(auth.checkUsername("_tuan").available());
    }

    @Test
    void lockedLearnerCannotLogInAndIsLoggedOut() {
        String token = auth.register("hoa", "matkhau1");
        accounts.lock("hoa");
        auth.endSessionsOf(accounts.byName.get("hoa").id());
        assertFalse(auth.session(token).isPresent());
        assertEquals(403, assertThrows(ApiException.class, () -> auth.login("hoa", "matkhau1")).status());
        // a wrong password does not reveal that the account exists and is locked
        assertEquals(401, assertThrows(ApiException.class, () -> auth.login("hoa", "sai")).status());
    }

    @Test
    void newAccountsGetAnAnimalIcon() {
        auth.register("thu", "matkhau1");
        assertTrue(Avatars.isValid(accounts.byName.get("thu").avatar()));
    }

    @Test
    void promotedAccountIsAdminAtOnceAndAtNextLogin() {
        String token = auth.register("quanly", "matkhau1");
        long id = accounts.byName.get("quanly").id();
        accounts.promote("quanly");
        auth.applyRole(id, Role.ADMIN);
        assertEquals(Role.ADMIN, auth.session(token).orElseThrow().role());
        assertEquals(Role.ADMIN, auth.session(auth.login("quanly", "matkhau1")).orElseThrow().role());

        auth.applyRole(id, Role.LEARNER);
        assertEquals(Role.LEARNER, auth.session(token).orElseThrow().role());
    }

    @Test
    void changingPasswordNeedsTheCurrentOneAndLogsOutOtherDevices() {
        String here = auth.register("doimk", "matkhau1");
        String other = auth.login("doimk", "matkhau1");
        long id = accounts.byName.get("doimk").id();

        assertEquals(400, assertThrows(ApiException.class,
                () -> auth.changePassword(id, "sai", "matkhau2", here)).status());
        assertEquals(400, assertThrows(ApiException.class,
                () -> auth.changePassword(id, "matkhau1", "123", here)).status());
        assertEquals(400, assertThrows(ApiException.class,
                () -> auth.changePassword(id, "matkhau1", "matkhau1", here)).status());

        auth.changePassword(id, "matkhau1", "matkhau2", here);
        assertTrue(auth.session(here).isPresent());
        assertFalse(auth.session(other).isPresent());
        assertThrows(ApiException.class, () -> auth.login("doimk", "matkhau1"));
        assertTrue(auth.session(auth.login("doimk", "matkhau2")).isPresent());
    }

    @Test
    void adminResetSetsTheDefaultPasswordAndLogsTheLearnerOut() {
        String token = auth.register("quenmk", "matkhau1");
        long id = accounts.byName.get("quenmk").id();
        auth.resetPassword(id);
        assertFalse(auth.session(token).isPresent());
        assertThrows(ApiException.class, () -> auth.login("quenmk", "matkhau1"));
        String again = auth.login("quenmk", "000000");
        auth.changePassword(id, "000000", "matkhau2", again);
        assertTrue(auth.session(auth.login("quenmk", "matkhau2")).isPresent());
        assertEquals(404, assertThrows(ApiException.class, () -> auth.resetPassword(999)).status());

        accounts.promote("quenmk");
        assertEquals(400, assertThrows(ApiException.class, () -> auth.resetPassword(id)).status());
        assertTrue(auth.session(auth.login("quenmk", "matkhau2")).isPresent());
    }

    @Test
    void registrationsAreRateLimited() {
        for (int i = 0; i < AuthService.REGISTRATIONS_PER_HOUR; i++) {
            auth.register("hocvien" + (100 + i), "matkhau1");
        }
        assertEquals(429, assertThrows(ApiException.class, () -> auth.register("motnguoi", "matkhau1")).status());
        clock.now = clock.now.plus(Duration.ofHours(1)).plusSeconds(1);
        assertTrue(auth.session(auth.register("motnguoi", "matkhau1")).isPresent());
    }

    @Test
    void missingPasswordConfigIsReported() {
        AuthService unconfigured = new AuthService(new AppProperties("storage", null, null, null,
                new AppProperties.Admin("admin", ""), new AppProperties.Learner("hocvien", ""), null), accounts, clock);
        assertEquals(503, assertThrows(ApiException.class, () -> unconfigured.login("admin", "")).status());
    }
}
