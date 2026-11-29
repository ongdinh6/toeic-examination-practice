package com.toeicpractice.auth;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Base64;

import org.junit.jupiter.api.Test;

class PasswordHasherTest {

    @Test
    void hashVerifiesOnlyTheSamePassword() {
        String stored = PasswordHasher.hash("mật khẩu 123");
        assertTrue(PasswordHasher.matches("mật khẩu 123", stored));
        assertFalse(PasswordHasher.matches("mật khẩu 124", stored));
        assertFalse(PasswordHasher.matches(null, stored));
    }

    @Test
    void storedValueIsBase64OfASaltedHashNotOfThePassword() {
        String a = PasswordHasher.hash("matkhau1");
        String b = PasswordHasher.hash("matkhau1");
        assertNotEquals(a, b); // random salt
        String[] parts = a.split("\\$");
        assertTrue(a.startsWith("pbkdf2_sha256$" + PasswordHasher.ITERATIONS + "$"));
        Base64.getDecoder().decode(parts[2]);
        Base64.getDecoder().decode(parts[3]);
        assertFalse(a.contains(Base64.getEncoder().encodeToString("matkhau1".getBytes())));
    }

    @Test
    void malformedStoredValuesNeverMatch() {
        assertFalse(PasswordHasher.matches("x", null));
        assertFalse(PasswordHasher.matches("x", "plain"));
        assertFalse(PasswordHasher.matches("x", "pbkdf2_sha256$abc$!!$!!"));
    }
}
