package com.store.api.config.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@ConditionalOnProperty(name = "app.mcp.remote.enabled", havingValue = "true")
class McpResourceController {
    private final McpOAuthSettings settings;

    McpResourceController(McpOAuthSettings settings) {
        this.settings = settings;
    }

    @GetMapping(McpOAuthSettings.RESOURCE_METADATA)
    Map<String, Object> discovery() {
        return Map.of("resource", settings.resource(),
                "authorization_servers", List.of(settings.issuer()),
                "scopes_supported", List.of(McpOAuthSettings.SCOPE),
                "bearer_methods_supported", List.of("header"));
    }
}
