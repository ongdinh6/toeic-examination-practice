package com.toeicpractice.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class SpaCacheFilterTest {

    @ParameterizedTest
    @CsvSource({
            "/",
            "/index.html",
            "/learners",
            "/learners/4",
            "/profile",
            "/exams/12",
            "/library/tests/3",
            "/favicon.svg",
    })
    void appPageIsRevalidatedEveryTime(String path) throws Exception {
        assertEquals("no-cache", cacheControl(path));
    }

    @ParameterizedTest
    @CsvSource({"/assets/index-BrJ7aSeI.js", "/assets/index-B9byGzOn.css"})
    void hashedAssetsAreCachedForAYear(String path) throws Exception {
        assertEquals("public, max-age=31536000, immutable", cacheControl(path));
    }

    @ParameterizedTest
    @CsvSource({"/api/auth/me", "/api/exams/3"})
    void apiResponsesAreLeftAlone(String path) throws Exception {
        assertNull(cacheControl(path));
    }

    private static String cacheControl(String path) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        MockHttpServletResponse response = new MockHttpServletResponse();
        new SpaCacheFilter().doFilter(request, response, new MockFilterChain());
        return response.getHeader("Cache-Control");
    }
}
