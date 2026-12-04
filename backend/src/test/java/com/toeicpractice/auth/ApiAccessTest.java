package com.toeicpractice.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ApiAccessTest {

    @ParameterizedTest
    @CsvSource({
            "POST, /api/auth/login",
            "POST, /api/auth/logout",
            "GET, /api/auth/me",
            "POST, /api/auth/register",
            "GET, /api/auth/username-check",
            "GET, /",
            "GET, /exams/5",
            "GET, /assets/index.js",
    })
    void onlyLoginAndTheAppShellAreOpen(String method, String path) {
        assertNull(ApiAccess.required(method, path));
    }

    @ParameterizedTest
    @CsvSource({
            "GET, /api/books",
            "GET, /api/exams",
            "GET, /api/exams/5",
            "GET, /api/exams/mistakes",
            "POST, /api/exams",
            "PUT, /api/exams/5/answers",
            "POST, /api/exams/5/submit",
            "DELETE, /api/exams/5",
            "POST, /api/questions/12/reports",
            "GET, /api/files/1/pages/20",
            "GET, /api/profile",
            "PUT, /api/profile/avatar",
            "PUT, /api/profile/password",
    })
    void practiceNeedsTheLearnerAccount(String method, String path) {
        assertEquals(Role.LEARNER, ApiAccess.required(method, path));
    }

    @ParameterizedTest
    @CsvSource({
            "POST, /api/books",
            "GET, /api/files",
            "POST, /api/files",
            "POST, /api/imports",
            "GET, /api/imports/jobs",
            "POST, /api/imports/jobs/3/retry",
            "POST, /api/imports/jobs/retry-failed",
            "GET, /api/tests/1",
            "POST, /api/tests/1/publish",
            "POST, /api/tests/1/groups",
            "PUT, /api/groups/7",
            "DELETE, /api/groups/7",
            "PUT, /api/questions/12",
            "DELETE, /api/questions/12",
            "PUT, /api/questions/12/explanation",
            "GET, /api/explanations/status",
            "POST, /api/explanations/generate",
            "POST, /api/groups/7/questions",
            "POST, /api/reports/3/resolve",
            "GET, /api/some-new-endpoint",
            "GET, /api/admin/learners",
            "GET, /api/admin/learners/4",
            "PUT, /api/admin/learners/4/lock",
            "PUT, /api/admin/learners/4/role",
            "POST, /api/admin/learners/4/reset-password",
            "PUT, /api/profile/role",
            "PATCH, /api/exams/5",
    })
    void libraryNeedsTheAdmin(String method, String path) {
        assertEquals(Role.ADMIN, ApiAccess.required(method, path));
    }

    @Test
    void adminCanPractiseButLearnerCannotManageTheLibrary() {
        assertTrue(Role.ADMIN.allows(Role.LEARNER));
        assertTrue(Role.LEARNER.allows(Role.LEARNER));
        assertFalse(Role.LEARNER.allows(Role.ADMIN));
    }
}
