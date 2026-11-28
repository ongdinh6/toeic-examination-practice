package com.toeicpractice.auth;

import java.util.regex.Pattern;

/**
 * Which API calls are open to everyone. Everything else under /api needs the admin to be logged in
 * (deny by default, so a new library endpoint is protected without anyone remembering to add it).
 */
public final class AdminAccess {

    private AdminAccess() {
    }

    private static final Pattern PUBLIC_GET = Pattern.compile(
            "/api/books"                       // home page lists books with published tests
                    + "|/api/exams(/\\d+)?"            // practice
                    + "|/api/files/\\d+/pages/\\d+"); // original page images shown when reviewing an exam

    private static final Pattern PUBLIC_WRITE = Pattern.compile(
            "/api/exams(/\\d+(/answers|/submit)?)?"     // create, answer, submit, delete own exams
                    + "|/api/questions/\\d+/reports"    // learners report problems while practising
                    + "|/api/questions/\\d+/explanation");

    public static boolean isPublic(String method, String path) {
        if (path.startsWith("/api/auth/")) {
            return true;
        }
        if (!path.startsWith("/api/")) {
            return true; // not an API call
        }
        return switch (method) {
            case "GET", "HEAD" -> PUBLIC_GET.matcher(path).matches();
            case "OPTIONS" -> true;
            case "POST", "PUT", "DELETE" -> PUBLIC_WRITE.matcher(path).matches();
            default -> false;
        };
    }
}
