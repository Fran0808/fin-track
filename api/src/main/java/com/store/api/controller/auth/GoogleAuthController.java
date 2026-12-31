package com.store.api.controller.auth;

import com.store.api.config.security.UserContext;
import com.store.api.config.security.McpBrowserSession;
import com.store.api.model.dto.auth.GoogleAuthStatusResponse;
import com.store.api.model.dto.auth.GoogleAuthUrlResponse;
import com.store.api.model.dto.auth.UserResponse;
import com.store.api.model.entity.GoogleOAuthToken;
import com.store.api.model.entity.User;
import com.store.api.service.auth.GoogleOAuthService;
import com.store.api.service.auth.JwtService;
import com.store.api.service.auth.OAuthLoginSession;
import com.store.api.model.dto.auth.GoogleSessionRequest;
import com.store.api.model.dto.auth.GoogleSessionResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/auth/google")
@RequiredArgsConstructor
@Slf4j
public class GoogleAuthController {

    private final GoogleOAuthService googleOAuthService;
    private final JwtService jwtService;
    private final OAuthLoginSession loginSession;

    @Value("${google.oauth.frontend-success-url:http://localhost:5173?auth=google_connected}")
    private String frontendSuccessUrl;

    @Value("${google.oauth.frontend-error-url:http://localhost:5173?auth=google_error}")
    private String frontendErrorUrl;

    @GetMapping("/url")
    public ResponseEntity<GoogleAuthUrlResponse> getAuthorizationUrl(HttpServletRequest request) {
        var session = request.getSession(true);
        session.removeAttribute(McpBrowserSession.CONTEXT_KEY);
        String state = loginSession.begin(session);
        String url = googleOAuthService.buildAuthorizationUrl(state);
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store").body(new GoogleAuthUrlResponse(url));
    }

    @GetMapping("/callback")
    public ResponseEntity<Void> handleCallback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String error,
            @RequestParam(required = false) String state,
            HttpServletRequest request
    ) {
        var attempt = loginSession.consumeLogin(request.getSession(false), state);
        if (attempt == null || error != null || code == null || code.isBlank()) {
            log.warn("Google OAuth callback rejected");
            HttpHeaders headers = new HttpHeaders();
            headers.setLocation(URI.create(frontendErrorUrl));
            return new ResponseEntity<>(headers, HttpStatus.FOUND);
        }

        try {
            GoogleOAuthToken token = googleOAuthService.exchangeCodeForTokens(code);
            request.changeSessionId();
            HttpHeaders headers = new HttpHeaders();
            headers.setCacheControl("no-store");
            headers.set("Referrer-Policy", "no-referrer");
            if (attempt.resumePath() != null) {
                McpBrowserSession.signIn(request.getSession(false), token.getUser().getId());
                headers.setLocation(URI.create(attempt.resumePath()));
            } else {
                String jwt = jwtService.generateToken(token.getUser());
                String handoff = loginSession.issueHandoff(request.getSession(false), jwt);
                headers.setLocation(URI.create(frontendSuccessUrl + "#login_code=" + handoff));
            }
            return new ResponseEntity<>(headers, HttpStatus.FOUND);
        } catch (Exception ex) {
            log.warn("Google OAuth callback could not be completed");
            HttpHeaders headers = new HttpHeaders();
            headers.setLocation(URI.create(frontendErrorUrl));
            return new ResponseEntity<>(headers, HttpStatus.FOUND);
        }
    }

    @PostMapping("/session")
    public ResponseEntity<GoogleSessionResponse> redeemSession(@Valid @RequestBody GoogleSessionRequest body,
            HttpServletRequest request) {
        String token = loginSession.redeem(request.getSession(false), body.getCode());
        if (token == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store").body(new GoogleSessionResponse(token));
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> getCurrentUser() {
        User user = UserContext.getCurrentUser();
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .pictureUrl(user.getPictureUrl())
                .createdAt(user.getCreatedAt())
                .lastLoginAt(user.getLastLoginAt())
                .build());
    }

    @GetMapping("/status")
    public ResponseEntity<GoogleAuthStatusResponse> getStatus() {
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store").body(googleOAuthService.getStatus());
    }

    @PostMapping("/disconnect")
    public ResponseEntity<Void> disconnect() {
        googleOAuthService.disconnect();
        return ResponseEntity.noContent().build();
    }
}
