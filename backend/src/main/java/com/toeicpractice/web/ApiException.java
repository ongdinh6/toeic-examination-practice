package com.toeicpractice.web;

/** An error whose message is safe to show to the user, with the HTTP status to return. */
public class ApiException extends RuntimeException {
    private final int status;

    public ApiException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int status() {
        return status;
    }

    public static ApiException notFound(String what) {
        return new ApiException(404, "Không tìm thấy " + what);
    }
}
