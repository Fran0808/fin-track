package com.store.api.config.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;

@ConfigurationProperties("app.mcp.remote")
public record McpOAuthSettings(
        String issuer, String clientId, String clientSecretHash, String redirectUri) {
    public static final String ENDPOINT = "/mcp";
    public static final String RESOURCE_METADATA = "/.well-known/oauth-protected-resource" + ENDPOINT;
    public static final String AUTHORIZE = "/oauth2/authorize";
    public static final String TOKEN = "/oauth2/token";
    public static final String SCOPE = "fintrack.monthly.read";

    public McpOAuthSettings {
        URI origin = URI.create(issuer);
        boolean local = "127.0.0.1".equals(origin.getHost()) || "localhost".equals(origin.getHost());
        if (origin.getHost() == null || origin.getUserInfo() != null
                || !issuer.equals(origin.getScheme() + "://" + origin.getRawAuthority())
                || !("https".equals(origin.getScheme()) || local && "http".equals(origin.getScheme()))) {
            throw new IllegalArgumentException("Remote MCP issuer must be an HTTPS origin or HTTP on loopback");
        }
        URI callback = URI.create(redirectUri);
        boolean chatGptCallback = "https".equals(callback.getScheme()) && "chatgpt.com".equals(callback.getRawAuthority())
                && callback.getPath().matches("/connector/oauth/[A-Za-z0-9_-]+|/connector_platform_oauth_redirect")
                && callback.getRawQuery() == null && callback.getRawFragment() == null;
        boolean localCallback = local && "http".equals(callback.getScheme())
                && ("127.0.0.1".equals(callback.getHost()) || "localhost".equals(callback.getHost()))
                && callback.getUserInfo() == null && callback.getRawFragment() == null;
        if (clientId == null || !clientId.matches("[A-Za-z0-9._-]{1,64}") || clientSecretHash == null
                || !clientSecretHash.matches("\\{bcrypt}\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53}")
                || !(chatGptCallback || localCallback)) {
            throw new IllegalArgumentException("Remote MCP requires an OAuth client, bcrypt secret and exact callback");
        }
    }

    public String resource() {
        return issuer + ENDPOINT;
    }

    public String registeredClientId() {
        return "fintrack-chatgpt:" + clientId;
    }
}
