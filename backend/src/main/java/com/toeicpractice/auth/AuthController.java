package com.toeicpractice.auth;

import java.time.Duration;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
    private final AccountService accounts;
    private final boolean secureCookie;

    public AuthController(AuthService auth, AccountService accounts, AppProperties props) {
        this.auth = auth;
        this.accounts = accounts;
        this.secureCookie = props.auth() != null && props.auth().secureCookie();
    }

    public record LoginInput(String username, String password) {
    }

    /**
     * {@code avatar}: animal icon key (auth.Avatars). {@code registered}: a self-registered account, which can change
     * its password and icon in the app (the config accounts cannot).
     */
    public record Me(boolean authenticated, String username, Role role, String avatar, boolean registered) {
        static final Me LOGGED_OUT = new Me(false, null, null, null, false);
    }

    private Me meOf(AuthService.Session s) {
        if (s.userId() == null) {
            return new Me(true, s.username(), s.role(), Avatars.forName(s.username()), false);
        }
        String avatar = accounts.findById(s.userId()).map(LearnerAccounts.Account::avatar)
                .orElse(Avatars.forName(s.username()));
        return new Me(true, s.username(), s.role(), avatar, true);
    }

    @PostMapping("/login")
    public ResponseEntity<Me> login(@RequestBody LoginInput in) {
        String token = auth.login(in.username(), in.password());
        AuthService.Session s = auth.session(token).orElseThrow();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(token, AuthService.SESSION_TTL).toString())
                .body(meOf(s));
    }

    /** Signs a new learner up and logs them in. A taken name answers 409 with free alternatives. */
    @PostMapping("/register")
    public ResponseEntity<Me> register(@RequestBody LoginInput in) {
        String token = auth.register(in.username(), in.password());
        AuthService.Session s = auth.session(token).orElseThrow();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(token, AuthService.SESSION_TTL).toString())
                .body(meOf(s));
    }

    /** Checked while the learner types, so the form can offer alternatives before submitting. */
    @GetMapping("/username-check")
    public AuthService.UsernameCheck checkUsername(@RequestParam String username) {
        return auth.checkUsername(username);
    }

    @ExceptionHandler(UsernameTakenException.class)
    public ResponseEntity<Map<String, Object>> taken(UsernameTakenException e) {
        return ResponseEntity.status(409).body(Map.of("message", e.getMessage(), "suggestions", e.suggestions()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Me> logout(HttpServletRequest request) {
        auth.logout(AuthInterceptor.tokenOf(request));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString())
                .body(Me.LOGGED_OUT);
    }

    @GetMapping("/me")
    public Me me(HttpServletRequest request) {
        return auth.session(AuthInterceptor.tokenOf(request))
                .map(this::meOf)
                .orElse(Me.LOGGED_OUT);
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
