package com.toeicpractice.web;

import java.io.IOException;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Cache rules for the React build served from {@code classpath:/static} in the production image.
 *
 * <p>Files under {@code /assets/} have a content hash in their name, so browsers may keep them for a year. The app
 * page itself ({@code /}, {@code /index.html} and the client routes forwarded by {@link SpaController}) must be
 * re-checked on every visit: it names the current bundle, and a stale copy keeps running the previous release.
 * Without this, index.html had no Cache-Control and the jar's fixed timestamp (1980) as Last-Modified, so browsers
 * kept it for long and every revalidation answered 304 — after a deploy some visitors still saw the old app.
 */
@Component
public class SpaCacheFilter extends OncePerRequestFilter {

    static final String APP_PAGE = "no-cache";
    static final String HASHED_ASSET = "public, max-age=31536000, immutable";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String policy = policyFor(request.getRequestURI());
        if (policy != null) {
            response.setHeader(HttpHeaders.CACHE_CONTROL, policy);
        }
        chain.doFilter(request, response);
    }

    /** {@code null} leaves the response alone (the API sets its own headers). */
    static String policyFor(String path) {
        if (path.startsWith("/api/")) {
            return null;
        }
        if (path.startsWith("/assets/")) {
            return HASHED_ASSET;
        }
        return APP_PAGE; // "/", "/index.html", client routes and the few unhashed files (favicon)
    }
}
