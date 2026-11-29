package com.toeicpractice.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

class UsernamePolicyTest {

    @Test
    void acceptsPlainNames() {
        assertNull(UsernamePolicy.problem("minh.anh_99"));
        assertNull(UsernamePolicy.problem("abc"));
        assertNotNull(UsernamePolicy.problem("ab"));
        assertNotNull(UsernamePolicy.problem(".abc"));
        assertNotNull(UsernamePolicy.problem("tên"));
        assertNotNull(UsernamePolicy.problem("a b c"));
        assertNotNull(UsernamePolicy.problem("a".repeat(UsernamePolicy.MAX + 1)));
    }

    @Test
    void suggestionsAreValidFreeAndCloseToTheWantedName() {
        Set<String> taken = Set.of("dinh", "dinh26");
        List<String> s = UsernamePolicy.suggestions("dinh", taken::contains, new Random(1), 2026);
        assertEquals(3, s.size());
        assertEquals("dinh_2026", s.get(0)); // dinh26 is taken, so the year comes first
        for (String name : s) {
            assertTrue(name.startsWith("dinh"), name);
            assertNull(UsernamePolicy.problem(name), name);
            assertFalse(taken.contains(name), name);
        }
    }

    @Test
    void accentsAndSpacesAreDroppedFromSuggestions() {
        List<String> s = UsernamePolicy.suggestions("Đình Ông", n -> false, new Random(1), 2026);
        assertEquals("dinhong26", s.get(0));
    }

    @Test
    void tooShortOrLongBasesStillGiveValidNames() {
        assertTrue(UsernamePolicy.suggestions("!", n -> false, new Random(1), 2026).get(0).startsWith("hocvien"));
        for (String name : UsernamePolicy.suggestions("x".repeat(40), n -> false, new Random(1), 2026)) {
            assertNull(UsernamePolicy.problem(name), name);
        }
    }
}
