package com.toeicpractice.auth;

import java.util.regex.Pattern;

/**
 * Which role an API call needs. The test content comes from copyrighted books, so nothing but login itself is open
 * to anonymous visitors: practice needs at least the shared learner account, and everything else under /api needs
 * the admin (deny by default, so a new library endpoint is protected without anyone remembering to add it).
 */
public final class ApiAccess {

    private ApiAccess() {
    }

    private static final Pattern PRACTICE_GET = Pattern.compile(
            "/api/books"                       // home page lists books with published tests
                    + "|/api/exams(/\\d+)?"            // practice
                    + "|/api/files/\\d+/pages/\\d+"   // original page images shown when reviewing an exam
                    + "|/api/profile");                // own profile and study journal

    private static final Pattern PRACTICE_WRITE = Pattern.compile(
            "/api/exams(/\\d+(/answers|/submit)?)?"     // create, answer, submit, delete exams
                    + "|/api/questions/\\d+/reports"    // learners report problems while practising
                    + "|/api/questions/\\d+/explanation"
                    + "|/api/profile/(avatar|password)"); // own icon and password

    /** The role the call needs, or {@code null} when anyone may make it. */
    public static Role required(String method, String path) {
        if (!path.startsWith("/api/") || path.startsWith("/api/auth/") || "OPTIONS".equals(method)) {
            return null; // the SPA's own files, login/logout/me, CORS preflight
        }
        boolean practice = switch (method) {
            case "GET", "HEAD" -> PRACTICE_GET.matcher(path).matches();
            case "POST", "PUT", "DELETE" -> PRACTICE_WRITE.matcher(path).matches();
            default -> false;
        };
        return practice ? Role.LEARNER : Role.ADMIN;
    }
}
