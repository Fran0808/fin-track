package com.store.api.config.security;

import com.store.api.service.auth.GoogleOAuthService;
import com.store.api.service.auth.OAuthLoginSession;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.InMemoryRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.OAuth2TokenFormat;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenClaimsContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Collections;
import java.util.List;

import static com.store.api.config.security.McpOAuthSettings.*;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.mcp.remote.enabled", havingValue = "true")
@EnableConfigurationProperties(McpOAuthSettings.class)
class McpAuthorizationConfig {
    @Bean
    RegisteredClientRepository mcpClients(McpOAuthSettings settings) {
        var client = RegisteredClient.withId(settings.registeredClientId())
                .clientId(settings.clientId())
                .clientName("ChatGPT")
                .clientSecret(settings.clientSecretHash())
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                .redirectUri(settings.redirectUri())
                .scope(SCOPE)
                .scope("offline_access")
                .clientSettings(ClientSettings.builder().requireProofKey(true).requireAuthorizationConsent(true).build())
                .tokenSettings(TokenSettings.builder()
                        .accessTokenFormat(OAuth2TokenFormat.REFERENCE)
                        .authorizationCodeTimeToLive(Duration.ofMinutes(2))
                        .accessTokenTimeToLive(Duration.ofMinutes(15))
                        .refreshTokenTimeToLive(Duration.ofDays(30))
                        .reuseRefreshTokens(false)
                        .build())
                .build();
        return new InMemoryRegisteredClientRepository(client);
    }

    @Bean
    OAuth2AuthorizationService mcpAuthorizations(JdbcOperations jdbc, RegisteredClientRepository clients) {
        return new JdbcOAuth2AuthorizationService(jdbc, clients);
    }

    @Bean
    OAuth2AuthorizationConsentService mcpConsents(JdbcOperations jdbc, RegisteredClientRepository clients) {
        return new JdbcOAuth2AuthorizationConsentService(jdbc, clients);
    }

    @Bean
    AuthorizationServerSettings mcpAuthorizationServer(McpOAuthSettings settings) {
        return AuthorizationServerSettings.builder().issuer(settings.issuer()).build();
    }

    @Bean
    OAuth2TokenCustomizer<OAuth2TokenClaimsContext> mcpAudience(McpOAuthSettings settings) {
        return context -> context.getClaims()
                .claim("iss", settings.issuer())
                .audience(Collections.singletonList(settings.resource()));
    }

    @Bean
    @Order(1)
    SecurityFilterChain mcpOAuthChain(HttpSecurity http, McpOAuthSettings settings,
                                     GoogleOAuthService google, OAuthLoginSession login) throws Exception {
        var authorizationServer = new OAuth2AuthorizationServerConfigurer();
        return http.securityMatcher(authorizationServer.getEndpointsMatcher())
                .with(authorizationServer, oauth -> oauth.authorizationServerMetadataEndpoint(metadata ->
                        metadata.authorizationServerMetadataCustomizer(builder ->
                                builder.scopes(scopes -> scopes.addAll(List.of(SCOPE, "offline_access"))))))
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .securityContext(context -> context.securityContextRepository(McpBrowserSession.repository()))
                .requestCache(AbstractHttpConfigurer::disable)
                .exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, ex) -> {
                    String path = path(request);
                    String query = request.getQueryString();
                    if (!AUTHORIZE.equals(path) || !"GET".equals(request.getMethod()) || query == null) {
                        response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                        return;
                    }
                    String state = login.begin(request.getSession(true), AUTHORIZE + "?" + query);
                    response.setHeader("Cache-Control", "no-store");
                    response.setHeader("Referrer-Policy", "no-referrer");
                    response.sendRedirect(google.buildAuthorizationUrl(state));
                }))
                .addFilterBefore(new ResourceParameterFilter(settings.resource()), SecurityContextHolderFilter.class)
                .build();
    }

    private static String path(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    private static final class ResourceParameterFilter extends OncePerRequestFilter {
        private final String resource;

        ResourceParameterFilter(String resource) {
            this.resource = resource;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            String path = path(request);
            boolean authorize = AUTHORIZE.equals(path) && "GET".equals(request.getMethod());
            boolean token = TOKEN.equals(path) && "POST".equals(request.getMethod());
            if (authorize || token) {
                String[] values = request.getParameterValues("resource");
                // The sole registered client and every grant are pinned to one resource.
                if (values != null && (values.length != 1 || !resource.equals(values[0]))) {
                    response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                    response.setContentType("application/json");
                    response.setHeader("Cache-Control", "no-store");
                    response.getWriter().write("{\"error\":\"invalid_target\"}");
                    return;
                }
            }
            chain.doFilter(request, response);
        }
    }
}
