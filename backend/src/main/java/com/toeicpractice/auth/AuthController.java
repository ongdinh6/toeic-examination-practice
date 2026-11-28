package com.toeicpractice.auth;

import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    public record LoginInput(String username, String password) {
    }

    public record Me(boolean authenticated, String username) {
    }

    @PostMapping("/login")
    public ResponseEntity<Me> login(@RequestBody LoginInput in) {
        String token = auth.login(in.username(), in.password());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(token, AuthService.SESSION_TTL).toString())
                .body(new Me(true, auth.session(token).orElseThrow().username()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Me> logout(HttpServletRequest request) {
        auth.logout(AuthInterceptor.tokenOf(request));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString())
                .body(new Me(false, null));
    }

    @GetMapping("/me")
    public Me me(HttpServletRequest request) {
        return auth.session(AuthInterceptor.tokenOf(request))
                .map(s -> new Me(true, s.username()))
                .orElse(new Me(false, null));
    }

    /** HttpOnly so page scripts cannot read it; SameSite=Lax blocks it on cross-site POSTs. */
    private static ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(AuthInterceptor.COOKIE, value)
                .httpOnly(true)
                .sameSite("Lax")
                .path("/api")
                .maxAge(maxAge)
                .build();
    }
}
