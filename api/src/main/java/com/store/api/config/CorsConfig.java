package com.store.api.config;

import com.store.api.config.security.McpOAuthSettings;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.List;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;

@Configuration
public class CorsConfig {

    @Value("${app.cors.allowed-origins:http://localhost:5173}")
    private String allowedOrigins = "http://localhost:5173";

    @Value("${app.mcp.remote.enabled:false}")
    private boolean remoteMcpEnabled;

    @Bean
    public FilterRegistrationBean<CorsFilter> corsFilterRegistration() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = Arrays.stream(allowedOrigins.split(",")).map(String::trim).filter(value -> !value.isBlank()).toList();
        if (origins.isEmpty() || origins.stream().anyMatch(value -> value.contains("*"))) {
            throw new IllegalStateException("CORS_ALLOWED_ORIGINS must list explicit origins");
        }
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setExposedHeaders(List.of("X-Fintrack-Review-Filter", "X-Fintrack-Merchant-Filter",
                "X-Fintrack-Category-Filter", "X-Fintrack-Card-Filter"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        if (remoteMcpEnabled) {
            var mcp = new CorsConfiguration();
            mcp.setAllowedOrigins(List.of("https://chatgpt.com"));
            mcp.setAllowedMethods(List.of("GET", "POST", "OPTIONS", "DELETE"));
            mcp.setAllowedHeaders(List.of("Accept", "Authorization", "Content-Type", "MCP-Protocol-Version"));
            mcp.setExposedHeaders(List.of("WWW-Authenticate", "MCP-Protocol-Version"));
            mcp.setAllowCredentials(false);
            source.registerCorsConfiguration(McpOAuthSettings.ENDPOINT, mcp);
            source.registerCorsConfiguration(McpOAuthSettings.RESOURCE_METADATA, mcp);
        }
        source.registerCorsConfiguration("/**", configuration);
        FilterRegistrationBean<CorsFilter> registration = new FilterRegistrationBean<>(new CorsFilter(source));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
