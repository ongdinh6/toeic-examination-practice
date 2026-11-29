package com.toeicpractice.auth;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** What a registered username may look like, and the alternatives offered when the wanted one is taken. */
public final class UsernamePolicy {

    public static final int MIN = 3;
    public static final int MAX = 30;
    public static final int MIN_PASSWORD = 6;
    public static final int MAX_PASSWORD = 100;
    private static final Pattern VALID = Pattern.compile("[a-z0-9][a-z0-9._]{" + (MIN - 1) + "," + (MAX - 1) + "}");
    private static final int SUGGESTIONS = 3;

    private UsernamePolicy() {
    }

    /** Lowercase and trimmed; usernames are compared case-insensitively. */
    public static String normalize(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    /** {@code null} when the (normalized) name is acceptable, otherwise the reason in Vietnamese. */
    public static String problem(String username) {
        if (username.length() < MIN || username.length() > MAX) {
            return "Tên đăng nhập cần từ " + MIN + " đến " + MAX + " ký tự";
        }
        if (!VALID.matcher(username).matches()) {
            return "Tên đăng nhập chỉ gồm chữ không dấu, số, dấu chấm hoặc gạch dưới, và bắt đầu bằng chữ hoặc số";
        }
        return null;
    }

    public static String passwordProblem(String password) {
        if (password == null || password.length() < MIN_PASSWORD) {
            return "Mật khẩu cần ít nhất " + MIN_PASSWORD + " ký tự";
        }
        if (password.length() > MAX_PASSWORD) {
            return "Mật khẩu dài tối đa " + MAX_PASSWORD + " ký tự";
        }
        return null;
    }

    /**
     * Up to three free names close to what the learner typed: the name with a number or a year appended. Accents
     * and characters that are not allowed are dropped first ("Đình Ông" -> "dinhong").
     */
    public static List<String> suggestions(String wanted, Predicate<String> taken, Random random, int year) {
        String base = toBase(wanted);
        Set<String> candidates = new LinkedHashSet<>();
        candidates.add(base + (year % 100));
        candidates.add(base + "_" + year);
        for (int i = 0; i < 20; i++) {
            candidates.add(base + (10 + random.nextInt(90)));
            candidates.add(base + "." + (100 + random.nextInt(900)));
        }
        List<String> free = new ArrayList<>();
        for (String c : candidates) {
            if (problem(c) == null && !taken.test(c)) {
                free.add(c);
                if (free.size() == SUGGESTIONS) {
                    break;
                }
            }
        }
        return free;
    }

    private static String toBase(String wanted) {
        String s = Normalizer.normalize(normalize(wanted).replace('đ', 'd'), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^a-z0-9._]", "")
                .replaceAll("^[._]+", "");
        if (s.length() < MIN) {
            s = "hocvien" + s;
        }
        // leave room for the suffix ("_2026" is the longest)
        return s.length() > MAX - 5 ? s.substring(0, MAX - 5) : s;
    }
}
