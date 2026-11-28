package com.toeicpractice.auth;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AdminAccessTest {

    @ParameterizedTest
    @CsvSource({
            "POST, /api/auth/login",
            "GET, /api/auth/me",
            "GET, /api/books",
            "GET, /api/exams",
            "GET, /api/exams/5",
            "POST, /api/exams",
            "PUT, /api/exams/5/answers",
            "POST, /api/exams/5/submit",
            "DELETE, /api/exams/5",
            "POST, /api/questions/12/reports",
            "POST, /api/questions/12/explanation",
            "GET, /api/files/1/pages/20",
    })
    void practiceIsOpen(String method, String path) {
        assertTrue(AdminAccess.isPublic(method, path));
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
            "POST, /api/groups/7/questions",
            "POST, /api/reports/3/resolve",
            "GET, /api/some-new-endpoint",
            "PATCH, /api/exams/5",
    })
    void libraryNeedsLogin(String method, String path) {
        assertFalse(AdminAccess.isPublic(method, path));
    }
}
