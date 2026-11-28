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

import com.toeicpractice.config.AppProperties;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;
    private final boolean secureCookie;

    public AuthController(AuthService auth, AppProperties props) {
        this.auth = auth;
        this.secureCookie = props.auth() != null && props.auth().secureCookie();
    }

    public record LoginInput(String username, String password) {
    }

    public record Me(boolean authenticated, String username, Role role) {
    }

    @PostMapping("/login")
    public ResponseEntity<Me> login(@RequestBody LoginInput in) {
        String token = auth.login(in.username(), in.password());
        AuthService.Session s = auth.session(token).orElseThrow();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(token, AuthService.SESSION_TTL).toString())
                .body(new Me(true, s.username(), s.role()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Me> logout(HttpServletRequest request) {
        auth.logout(AuthInterceptor.tokenOf(request));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString())
                .body(new Me(false, null, null));
    }

    @GetMapping("/me")
    public Me me(HttpServletRequest request) {
        return auth.session(AuthInterceptor.tokenOf(request))
                .map(s -> new Me(true, s.username(), s.role()))
                .orElse(new Me(false, null, null));
    }

    /**
     * HttpOnly so page scripts cannot read it; SameSite=Lax blocks it on cross-site POSTs; Secure on HTTPS
     * deployments so it is never sent in clear text.
     */
    private ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(AuthInterceptor.COOKIE, value)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/api")
                .maxAge(maxAge)
                .build();
    }
}
