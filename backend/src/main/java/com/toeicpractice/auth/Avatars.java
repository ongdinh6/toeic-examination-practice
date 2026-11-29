package com.toeicpractice.auth;

import java.util.List;
import java.util.Random;

/** The animal icons an account can have. The frontend maps each key to an emoji (frontend/src/avatars.ts). */
public final class Avatars {

    public static final List<String> KEYS = List.of(
            "dog", "cat", "fox", "panda", "koala", "tiger", "lion", "rabbit", "bear", "frog",
            "monkey", "penguin", "owl", "turtle", "unicorn", "octopus", "dolphin", "giraffe", "elephant", "hedgehog");

    private Avatars() {
    }

    public static String random(Random random) {
        return KEYS.get(random.nextInt(KEYS.size()));
    }

    /** Stable icon for accounts without a stored one (the config accounts). */
    public static String forName(String username) {
        return KEYS.get(Math.floorMod(username == null ? 0 : username.hashCode(), KEYS.size()));
    }

    public static boolean isValid(String key) {
        return key != null && KEYS.contains(key);
    }
}
