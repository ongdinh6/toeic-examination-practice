package com.toeicpractice.auth;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Rejects API calls whose session cookie is missing or lacks the role {@link ApiAccess} asks for. */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    public static final String COOKIE = "toeic_admin";
    /** Request attribute holding the caller's {@link AuthService.Session}, for {@code @RequestAttribute}. */
    public static final String SESSION = "toeicSession";

    private final AuthService auth;

    public AuthInterceptor(AuthService auth) {
        this.auth = auth;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        Role required = ApiAccess.required(request.getMethod(), request.getRequestURI());
        if (required == null) {
            return true;
        }
        Optional<AuthService.Session> session = auth.session(tokenOf(request));
        if (session.isEmpty()) {
            return reject(response, HttpServletResponse.SC_UNAUTHORIZED,
                    "{\"message\":\"Cần đăng nhập để luyện đề\",\"authRequired\":true}");
        }
        if (!session.get().role().allows(required)) {
            return reject(response, HttpServletResponse.SC_FORBIDDEN,
                    "{\"message\":\"Chỉ tài khoản quản trị mới dùng được chức năng này\"}");
        }
        request.setAttribute(SESSION, session.get());
        return true;
    }

    private static boolean reject(HttpServletResponse response, int status, String json) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(json);
        return false;
    }

    public static String tokenOf(HttpServletRequest request) {
        if (request.getCookies() == null) {
            return null;
        }
        for (Cookie c : request.getCookies()) {
            if (COOKIE.equals(c.getName())) {
                return c.getValue();
            }
        }
        return null;
    }
}
