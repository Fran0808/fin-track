package com.store.api.config.security;

import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

import java.util.List;

public final class McpBrowserSession {
    public static final String CONTEXT_KEY = McpBrowserSession.class.getName();

    private McpBrowserSession() {}

    static HttpSessionSecurityContextRepository repository() {
        var repository = new HttpSessionSecurityContextRepository();
        repository.setSpringSecurityContextKey(CONTEXT_KEY);
        return repository;
    }

    public static void signIn(HttpSession session, Long userId) {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(userId.toString(), null, List.of()));
        session.setAttribute(CONTEXT_KEY, context);
    }
}
