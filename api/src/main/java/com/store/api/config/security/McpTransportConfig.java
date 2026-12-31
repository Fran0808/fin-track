package com.store.api.config.security;

import com.store.api.model.entity.User;
import com.store.api.repository.UserRepository;
import com.store.api.service.analytics.MonthlyCashflowService;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpStatelessSyncServer;
import io.modelcontextprotocol.server.transport.HttpServletStatelessServerTransport;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.ServerCapabilities;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import io.modelcontextprotocol.spec.McpSchema.ToolAnnotations;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.store.api.config.security.McpOAuthSettings.*;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.mcp.remote.enabled", havingValue = "true")
class McpTransportConfig {
    private static final String OWNER = McpTransportConfig.class.getName() + ".owner";
    private static final String INPUT_SCHEMA = """
            {"type":"object","properties":{"anio":{"type":"integer","minimum":2001,"maximum":9999},
            "mes":{"type":"integer","minimum":1,"maximum":12}},"required":["anio","mes"],"additionalProperties":false}
            """;
    private static final String OUTPUT_SCHEMA = """
            {"type":"object","properties":{
              "esDemostracion":{"const":false},"moneda":{"const":"PEN"},
              "desde":{"type":"string"},"hasta":{"type":"string"},
              "ingresos":{"type":"string"},"gastos":{"type":"string"},
              "transferenciasPropias":{"type":"string"},"flujoNeto":{"type":"string"}
            },"required":["esDemostracion","moneda","desde","hasta","ingresos","gastos",
            "transferenciasPropias","flujoNeto"],"additionalProperties":false}
            """;

    @Bean
    HttpServletStatelessServerTransport mcpTransport() {
        return HttpServletStatelessServerTransport.builder()
                .messageEndpoint(ENDPOINT)
                .jsonMapper(McpJsonDefaults.getMapper())
                .maxRequestSize(64 * 1024)
                .contextExtractor(request -> {
                    Object owner = request.getAttribute(OWNER);
                    return owner instanceof User ? McpTransportContext.create(Map.of(OWNER, owner))
                            : McpTransportContext.EMPTY;
                })
                .build();
    }

    @Bean(destroyMethod = "closeGracefully")
    McpStatelessSyncServer mcpServer(HttpServletStatelessServerTransport transport,
                                     @Lazy MonthlyCashflowService cashflow, ObjectMapper json) {
        var mapper = McpJsonDefaults.getMapper();
        var tool = Tool.builder().name("resumen_mensual")
                .description("Consulta ingresos, gastos, transferencias propias y flujo neto mensual en FinTrack.")
                .annotations(ToolAnnotations.builder().readOnlyHint(true).openWorldHint(false).build())
                .inputSchema(mapper, INPUT_SCHEMA)
                .outputSchema(mapper, OUTPUT_SCHEMA)
                .build();
        return McpServer.sync(transport)
                .serverInfo("fintrack", "0.2.0")
                .capabilities(ServerCapabilities.builder().tools(false).build())
                .toolCall(tool, (context, request) -> {
                    if (!(context.get(OWNER) instanceof User owner)) {
                        return error("Autoriza el acceso a FinTrack para consultar el resumen.");
                    }
                    UserContext.setCurrentUser(owner);
                    try {
                        int year = ((Number) request.arguments().get("anio")).intValue();
                        int month = ((Number) request.arguments().get("mes")).intValue();
                        var period = cashflow.read(year, month);
                        var net = new BigDecimal(period.monthlyIncome()).subtract(new BigDecimal(period.monthlyExpense()));
                        var result = Map.of("esDemostracion", false, "moneda", period.currency(),
                                "desde", DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(period.periodStart()),
                                "hasta", DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(period.periodEnd()),
                                "ingresos", period.monthlyIncome(), "gastos", period.monthlyExpense(),
                                "transferenciasPropias", period.internalTransfersAmount(), "flujoNeto", net.toPlainString());
                        return CallToolResult.builder().structuredContent(result)
                                .addTextContent(json.writeValueAsString(result)).build();
                    } catch (ResponseStatusException ex) {
                        return error(ex.getStatusCode().value() == 422 ? "Ese mes todavía no ha comenzado." : "Período inválido.");
                    } finally {
                        UserContext.clear();
                    }
                }).build();
    }

    @Bean
    ServletRegistrationBean<HttpServletStatelessServerTransport> mcpServlet(
            HttpServletStatelessServerTransport transport, McpStatelessSyncServer server) {
        var registration = new ServletRegistrationBean<>(transport, ENDPOINT);
        registration.setName("fintrackMcp");
        return registration;
    }

    @Bean
    FilterRegistrationBean<McpBearerFilter> mcpBearerRegistration(
            McpOAuthSettings settings, @Lazy OAuth2AuthorizationService authorizations, @Lazy UserRepository users) {
        var registration = new FilterRegistrationBean<>(new McpBearerFilter(settings, authorizations, users));
        registration.addUrlPatterns(ENDPOINT);
        registration.setOrder(0);
        return registration;
    }

    private static CallToolResult error(String message) {
        return CallToolResult.builder().isError(true).addTextContent(message).build();
    }

    static final class McpBearerFilter extends OncePerRequestFilter {
        private final McpOAuthSettings settings;
        private final OAuth2AuthorizationService authorizations;
        private final UserRepository users;

        McpBearerFilter(McpOAuthSettings settings, OAuth2AuthorizationService authorizations, UserRepository users) {
            this.settings = settings;
            this.authorizations = authorizations;
            this.users = users;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            response.setHeader("Cache-Control", "no-store");
            String origin = request.getHeader("Origin");
            if (origin != null && !settings.issuer().equals(origin) && !"https://chatgpt.com".equals(origin)) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
            String authorization = request.getHeader("Authorization");
            if (authorization == null || !authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
                challenge(response, false);
                return;
            }
            String value = authorization.substring(7);
            var owner = value.matches("[A-Za-z0-9_-]{32,200}") ? findOwner(value) : Optional.<User>empty();
            if (owner.isEmpty()) {
                challenge(response, true);
                return;
            }
            request.setAttribute(OWNER, owner.get());
            chain.doFilter(request, response);
        }

        private Optional<User> findOwner(String token) {
            var authorization = authorizations.findByToken(token, OAuth2TokenType.ACCESS_TOKEN);
            if (authorization == null || !settings.registeredClientId().equals(authorization.getRegisteredClientId())) {
                return Optional.empty();
            }
            var access = authorization.getAccessToken();
            if (access == null || !access.isActive() || !access.getToken().getScopes().contains(SCOPE)
                    || access.getClaims() == null || !settings.issuer().equals(String.valueOf(access.getClaims().get("iss")))
                    || !List.of(settings.resource()).equals(access.getClaims().get("aud"))) {
                return Optional.empty();
            }
            try {
                return users.findById(Long.parseLong(authorization.getPrincipalName()));
            } catch (NumberFormatException ex) {
                return Optional.empty();
            }
        }

        private void challenge(HttpServletResponse response, boolean invalid) {
            String challenge = "Bearer resource_metadata=\"" + settings.issuer() + RESOURCE_METADATA
                    + "\", scope=\"" + SCOPE + "\"";
            response.setHeader("WWW-Authenticate", invalid ? challenge + ", error=\"invalid_token\"" : challenge);
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        }
    }
}
