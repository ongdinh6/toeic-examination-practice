package com.toeicpractice.auth;

import java.time.Instant;
import java.util.Optional;

/** Storage of registered accounts, kept behind an interface so {@link AuthService} is testable without a DB. */
public interface LearnerAccounts {

    record Account(long id, String username, String passwordHash, boolean locked, Role role, String avatar) {
    }

    /** {@code username} is already normalized (lowercase). */
    Optional<Account> find(String username);

    Optional<Account> findById(long id);

    boolean exists(String username);

    /** Throws {@link UsernameTakenException} if someone took the name in the meantime. */
    Account create(String username, String passwordHash, String avatar);

    void updatePassword(long id, String passwordHash);

    void recordLogin(long id, Instant at);
}
