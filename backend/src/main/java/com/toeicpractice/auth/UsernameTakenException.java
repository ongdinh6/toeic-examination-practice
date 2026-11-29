package com.toeicpractice.auth;

import java.util.List;

/** Registration with a name that is already used; carries free names to offer instead. */
public class UsernameTakenException extends RuntimeException {
    private final List<String> suggestions;

    public UsernameTakenException(List<String> suggestions) {
        super("Tên đăng nhập đã có người dùng");
        this.suggestions = suggestions;
    }

    public List<String> suggestions() {
        return suggestions;
    }
}
