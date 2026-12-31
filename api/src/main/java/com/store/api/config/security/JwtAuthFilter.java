package com.store.api.config.security;

import com.store.api.model.entity.User;
import com.store.api.controller.analytics.McpAccessController;
import com.store.api.repository.UserRepository;
import com.store.api.service.auth.JwtService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.cors.CorsUtils;

import java.io.IOException;
import java.util.Optional;
import java.util.regex.Pattern;

@Component
@Order(1)
@RequiredArgsConstructor
@Slf4j
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final String AUTH_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String DEVICE_TOKEN_HEADER = "X-Device-Token";
    private static final Pattern DASHBOARD_ASSET = Pattern.compile("/assets/[A-Za-z0-9_-][A-Za-z0-9._-]*");

    private final JwtService jwtService;
    private final UserRepository userRepository;

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        UserContext.clear();
        try {
            String path = request.getRequestURI().substring(request.getContextPath().length());
            boolean publicAuthEndpoint = "GET".equals(request.getMethod())
                    && ("/api/v1/auth/google/url".equals(path)
                    || "/api/v1/auth/google/callback".equals(path));
            boolean isVerifyEndpoint = "POST".equals(request.getMethod())
                    && "/api/v1/user/pairing-info/verify".equals(path);

            boolean isSessionExchange = "POST".equals(request.getMethod())
                    && "/api/v1/auth/google/session".equals(path);
            if (isDashboardResource(request.getMethod(), path) || isRemoteMcpEndpoint(path)
                    || publicAuthEndpoint || isSessionExchange
                    || isVerifyEndpoint || CorsUtils.isPreFlightRequest(request)) {
                filterChain.doFilter(request, response);
                return;
            }

            Optional<User> user = Optional.empty();
            boolean isAppUpdateEndpoint = "GET".equals(request.getMethod())
                    && path.startsWith("/api/v1/app/");

            // 1. Check for Mobile Device Pairing Token header
            String deviceToken = request.getHeader(DEVICE_TOKEN_HEADER);
            if (deviceToken != null && !deviceToken.isBlank()) {
                user = userRepository.findByDevicePairingToken(deviceToken.trim());
                if (user.isEmpty()) {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"message\":\"Invalid or revoked device pairing token\"}");
                    return;
                }
                boolean isTransactionSync = "POST".equals(request.getMethod())
                        && ("/api/v1/transactions/sync".equals(path)
                        || "/api/v1/transactions/sync/batch".equals(path)
                        || "/api/v1/transactions/manual".equals(path));
                if (!isTransactionSync && !isAppUpdateEndpoint) {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"message\":\"Device credentials cannot access this endpoint\"}");
                    return;
                }
            }

            // 2. Use only the bearer credential accepted by the requested route.
            if (user.isEmpty()) {
                String authHeader = request.getHeader(AUTH_HEADER);
                if (authHeader != null && authHeader.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
                    String token = authHeader.substring(BEARER_PREFIX.length()).trim();
                    if (!token.isEmpty()) {
                        boolean isMcpRead = "GET".equals(request.getMethod())
                                && McpAccessController.MONTHLY_SUMMARY_PATH.equals(path);
                        Optional<Long> userId = isMcpRead
                                ? jwtService.extractMcpSummaryUserId(token)
                                : jwtService.extractUserId(token);
                        user = userId.flatMap(userRepository::findById);
                    }
                }
            }

            if (user.isEmpty()) {
                if (isAppUpdateEndpoint) {
                    filterChain.doFilter(request, response);
                    return;
                }
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setHeader("WWW-Authenticate", "Bearer");
                response.setContentType("application/json");
                response.getWriter().write("{\"message\":\"Authentication required\"}");
                return;
            }
            UserContext.setCurrentUser(user.get());
            filterChain.doFilter(request, response);
        } finally {
            UserContext.clear();
        }
    }

    // Spring Authorization Server and the exact /mcp servlet have their own authentication.
    private boolean isRemoteMcpEndpoint(String path) {
        return McpOAuthSettings.ENDPOINT.equals(path) || McpOAuthSettings.RESOURCE_METADATA.equals(path)
                || "/.well-known/oauth-authorization-server".equals(path)
                || McpOAuthSettings.AUTHORIZE.equals(path) || McpOAuthSettings.TOKEN.equals(path)
                || "/oauth2/revoke".equals(path);
    }

    private boolean isDashboardResource(String method, String path) {
        return ("GET".equals(method) || "HEAD".equals(method))
                && ("/".equals(path) || "/index.html".equals(path) || "/favicon.png".equals(path)
                || "/apple-touch-icon.png".equals(path) || DASHBOARD_ASSET.matcher(path).matches());
    }
}
