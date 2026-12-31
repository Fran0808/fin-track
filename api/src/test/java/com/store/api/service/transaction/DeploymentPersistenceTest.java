package com.store.api.service.transaction;

import com.jayway.jsonpath.JsonPath;
import com.store.api.config.security.JwtAuthFilter;
import com.store.api.config.security.UserContext;
import com.store.api.model.dto.email.EmailMessageDto;
import com.store.api.model.dto.transaction.TransactionSyncRequest;
import com.store.api.model.entity.GoogleOAuthToken;
import com.store.api.model.entity.User;
import com.store.api.model.enums.FlowType;
import com.store.api.repository.RawNotificationRepository;
import com.store.api.repository.TransactionRepository;
import com.store.api.repository.UserRepository;
import com.store.api.service.auth.JwtService;
import com.store.api.service.email.client.GmailApiClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import java.math.BigDecimal;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.function.Predicate;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Initialization deliberately fails if application tables already exist.
@EnabledIfEnvironmentVariable(named = "DEPLOYMENT_TEST_DATABASE_URL",
        matches = "^jdbc:postgresql://localhost:[0-9]+/fintrack_deployment_eval_[a-z0-9_]+$")
@ActiveProfiles("prod")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=${DEPLOYMENT_TEST_DATABASE_URL}",
        "spring.datasource.username=${TEST_DB_USER:postgres}",
        "spring.datasource.password=${TEST_DB_PASSWORD:synthetic-test-password}",
        "google.oauth.client-id=synthetic-client", "google.oauth.client-secret=synthetic-secret",
        "google.oauth.redirect-uri=https://fintrack.example.test/api/v1/auth/google/callback",
        "google.oauth.frontend-success-url=https://fintrack.example.test?auth=google_connected",
        "google.oauth.frontend-error-url=https://fintrack.example.test?auth=google_error",
        "app.server.public-url=https://fintrack.example.test", "app.cors.allowed-origins=https://fintrack.example.test",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=file:../scripts/migrations/20261014_empty_database.sql,file:../scripts/migrations/20261228_mcp_oauth.sql",
        "spring.jpa.hibernate.ddl-auto=validate", "spring.jpa.show-sql=false",
        "server.servlet.session.cookie.secure=false",
        "app.mcp.remote.enabled=true", "app.mcp.remote.client-id=test-chatgpt",
        "app.mcp.remote.redirect-uri=https://chatgpt.com/connector/oauth/test-fixture",
        "mail.sync.enabled=false", "jwt.secret=deployment-tests-only-signing-key-at-least-32-bytes"
})
class DeploymentPersistenceTest {
    private static final String OAUTH_CLIENT_SECRET = "synthetic-connector-secret";
    private static final String MCP_RESOURCE = "https://fintrack.example.test/mcp";
    private static final String MCP_CALLBACK = "https://chatgpt.com/connector/oauth/test-fixture";

    @org.springframework.test.context.DynamicPropertySource
    static void configureOAuthSecret(org.springframework.test.context.DynamicPropertyRegistry properties) {
        properties.add("app.mcp.remote.client-secret-hash", () -> "{bcrypt}"
                + new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode(OAUTH_CLIENT_SECRET));
    }

    @org.springframework.boot.test.web.server.LocalServerPort int port;
    @Autowired TransactionService service;
    @Autowired UserRepository users;
    @Autowired TransactionRepository transactions;
    @Autowired RawNotificationRepository rawLogs;
    @Autowired com.store.api.repository.GoogleOAuthTokenRepository googleTokens;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.store.api.service.auth.GoogleOAuthService google;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;
    @Autowired ManualTransactionService manual;
    @Autowired TransactionCorrectionService correction;
    @Autowired com.store.api.service.analytics.AnalyticsService analytics;
    @Autowired com.store.api.repository.CategoryRepository categories;
    @Autowired com.store.api.repository.ClassificationRuleRepository rules;
    @Autowired com.store.api.service.category.RuleHistoryService ruleHistory;
    @Autowired JwtService jwt;
    @Autowired org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService mcpAuthorizations;
    @Autowired JwtAuthFilter jwtAuthFilter;
    @Autowired WebApplicationContext webContext;
    @MockitoBean GmailApiClient gmail;

    @Test void ranksMerchantsByFrequencyAcrossTheWholeExpensePeriod() throws Exception {
        record Merchant(String name, int count, String expenseAmount) {}
        User owner = user(), other = user();
        List<Merchant> merchants = List.of(
                new Merchant("Tienda A", 1, "100.00"),
                new Merchant("Tienda B", 1, "90.00"),
                new Merchant("Tienda C", 1, "80.00"),
                new Merchant("Tienda D", 1, "70.00"),
                new Merchant("Tienda E", 1, "60.00"),
                new Merchant("Cafeteria", 7, "1.00"),
                new Merchant("Panaderia B", 3, "4.00"),
                new Merchant("Panaderia A", 3, "4.00"),
                new Merchant("Suministros", 3, "5.00"));
        LocalDateTime inPeriod = LocalDateTime.of(2024, 10, 9, 12, 0);
        List<TransactionSyncRequest> movements = new ArrayList<>();
        for (var merchant : merchants) {
            for (int i = 0; i < merchant.count(); i++) {
                var expense = request(merchant.name() + "-" + i);
                expense.setContactName(merchant.name());
                expense.setAmount(new BigDecimal(merchant.expenseAmount()));
                expense.setTransactionDate(inPeriod);
                movements.add(expense);
            }
        }
        var outside = request("outside-period");
        outside.setAmount(new BigDecimal("999.00"));
        outside.setTransactionDate(inPeriod.minusMonths(1));
        movements.add(outside);
        for (var flow : List.of(FlowType.INCOME, FlowType.INTERNAL_TRANSFER)) {
            var nonExpense = request(flow.name());
            nonExpense.setAmount(new BigDecimal("999.00"));
            nonExpense.setFlowType(flow);
            nonExpense.setTransactionDate(inPeriod);
            movements.add(nonExpense);
        }
        try {
            UserContext.setCurrentUser(owner);
            service.processBatch(movements);
            UserContext.setCurrentUser(other);
            var foreignExpense = request("foreign-expense");
            foreignExpense.setAmount(new BigDecimal("999.00"));
            foreignExpense.setTransactionDate(inPeriod);
            service.processAndSave(foreignExpense);
        } finally {
            UserContext.clear();
        }

        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(jwtAuthFilter).build();
        mvc.perform(get("/api/v1/analytics/period").header("Authorization", "Bearer " + jwt.generateToken(owner))
                        .param("year", "2024").param("month", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthlyExpense").value(446))
                .andExpect(jsonPath("$.topMerchants[*].merchantName",
                        contains("Tienda A", "Tienda B", "Tienda C", "Tienda D", "Tienda E")))
                .andExpect(jsonPath("$.topMerchantsByFrequency[*].merchantName",
                        contains("Cafeteria", "Suministros", "Panaderia A", "Panaderia B", "Tienda A")))
                .andExpect(jsonPath("$.topMerchantsByFrequency[0].transactionCount").value(7))
                .andExpect(jsonPath("$.topMerchantsByFrequency[0].totalAmount").value(7))
                .andExpect(jsonPath("$.topMerchantsByFrequency[0].percentage").value(1.6));
    }

    @Test void paymentBreakdownMatchesFilteredRowsTotalsAndCsvForEachCard() throws Exception {
        User owner = user(), other = user();
        String channel = "TARJETA_CREDITO_BCP";
        try {
            UserContext.setCurrentUser(owner);
            captureForCard("card-first", channel, "0011", "10.25", FlowType.EXPENSE);
            captureForCard("card-first-old-format", "tarjeta_credito_bcp", " 0011 ", "5.00", FlowType.EXPENSE);
            captureForCard("card-second", channel, "2222", "40.00", FlowType.EXPENSE);
            captureForCard("card-missing", channel, null, "12.50", FlowType.EXPENSE);
            captureForCard("card-blank", channel, " ", "5.00", FlowType.EXPENSE);
            captureForCard("different-channel", "TARJETA_DEBITO_BCP", "0011", "90.00", FlowType.EXPENSE);
            captureForCard("card-income", channel, "0011", "70.00", FlowType.INCOME);
            captureForCard("card-transfer", channel, "0011", "80.00", FlowType.INTERNAL_TRANSFER);
            UserContext.setCurrentUser(other);
            captureForCard("another-users-card", channel, "0011", "900.00", FlowType.EXPENSE);
        } finally {
            UserContext.clear();
        }

        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(jwtAuthFilter).build();
        String authorization = "Bearer " + jwt.generateToken(owner);
        String response = mvc.perform(get("/api/v1/analytics/period").header("Authorization", authorization)
                        .param("year", "2024").param("month", "10"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var analytics = JsonPath.parse(response);
        List<java.util.Map<String, Object>> groups = analytics.read("$.channelBreakdown[?(@.channel == '" + channel + "')]");
        assertEquals(3, groups.size());
        assertEquals(40.0, ((Number) groups.get(0).get("amount")).doubleValue());
        assertEquals(17.5, ((Number) groups.get(1).get("amount")).doubleValue());
        assertEquals(15.25, ((Number) groups.get(2).get("amount")).doubleValue());
        assertEquals("2222", groups.get(0).get("cardLast4"));
        assertNull(groups.get(1).get("cardLast4"));
        assertEquals("0011", groups.get(2).get("cardLast4"));

        String start = analytics.read("$.periodStart", String.class);
        String end = analytics.read("$.periodEnd", String.class);
        for (var group : groups) {
            String suffix = java.util.Objects.toString(group.get("cardLast4"), "");
            int count = ((Number) group.get("count")).intValue();
            double amount = ((Number) group.get("amount")).doubleValue();
            mvc.perform(get("/api/v1/transactions").header("Authorization", authorization)
                            .param("startDate", start).param("endDate", end).param("flowType", "EXPENSE")
                            .param("channel", channel).param("cardLast4", suffix).param("size", "1"))
                    .andExpect(status().isOk()).andExpect(header().string("X-Fintrack-Card-Filter", "APPLIED"))
                    .andExpect(jsonPath("$.totalElements").value(count))
                    .andExpect(jsonPath("$.summary.totalExpense").value(amount));
        }
        mvc.perform(get("/api/v1/transactions/export").header("Authorization", authorization)
                        .param("startDate", start).param("endDate", end).param("flowType", "EXPENSE")
                        .param("channel", channel).param("cardLast4", "0011"))
                .andExpect(status().isOk()).andExpect(header().string("X-Fintrack-Card-Filter", "APPLIED"))
                .andExpect(content().string(containsString("\"card-first\"")))
                .andExpect(content().string(containsString("\"card-first-old-format\"")))
                .andExpect(content().string(not(containsString("card-second"))))
                .andExpect(content().string(not(containsString("card-missing"))))
                .andExpect(content().string(not(containsString("different-channel"))))
                .andExpect(content().string(not(containsString("another-users-card"))));
    }

    private void captureForCard(String hash, String channel, String suffix, String amount, FlowType flow) {
        var entry = request(hash);
        entry.setChannel(channel);
        entry.setCardLast4(suffix);
        entry.setAmount(new BigDecimal(amount));
        entry.setFlowType(flow);
        entry.setTransactionDate(LocalDateTime.of(2024, 10, 1, 12, 0));
        service.processAndSave(entry);
    }

    @Test void mcpTokenSeesOnlyItsOwnersMonthlyTotalsAndCannotAccessOtherRoutes() throws Exception {
        User owner = user(), other = user();
        try {
            UserContext.setCurrentUser(owner);
            captureForCard("mcp-income", "TARJETA_CREDITO_BCP", "0011", "100.10", FlowType.INCOME);
            captureForCard("mcp-expense", "TARJETA_CREDITO_BCP", "0011", "24.99", FlowType.EXPENSE);
            captureForCard("mcp-transfer", "TARJETA_CREDITO_BCP", "0011", "60.00", FlowType.INTERNAL_TRANSFER);
            UserContext.setCurrentUser(other);
            captureForCard("mcp-other-expense", "TARJETA_CREDITO_BCP", "0011", "500.00", FlowType.EXPENSE);
        } finally {
            UserContext.clear();
        }

        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(jwtAuthFilter).build();
        String web = "Bearer " + jwt.generateToken(owner);
        var issued = mvc.perform(post("/api/v1/mcp/token").header("Authorization", web))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andReturn().getResponse().getContentAsString();
        String mcp = "Bearer " + JsonPath.parse(issued).read("$.token", String.class);
        String monthly = "/api/v1/mcp/monthly-summary";

        var dashboard = JsonPath.parse(mvc.perform(get("/api/v1/analytics/period")
                        .header("Authorization", web).param("year", "2024").param("month", "10"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var result = JsonPath.parse(mvc.perform(get(monthly).header("Authorization", mcp)
                        .param("year", "2024").param("month", "10").param("userId", other.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.currency").value("PEN"))
                .andExpect(jsonPath("$.monthlyIncome").value("100.10"))
                .andExpect(jsonPath("$.monthlyExpense").value("24.99"))
                .andExpect(jsonPath("$.internalTransfersAmount").value("60.00"))
                .andExpect(jsonPath("$.topMerchants").doesNotExist())
                .andReturn().getResponse().getContentAsString());
        for (String field : List.of("$.monthlyIncome", "$.monthlyExpense", "$.internalTransfersAmount")) {
            assertEquals(0, new BigDecimal(result.read(field, String.class))
                    .compareTo(new BigDecimal(dashboard.read(field, Number.class).toString())));
        }
        for (String field : List.of("$.periodStart", "$.periodEnd")) {
            assertEquals(dashboard.read(field, String.class), result.read(field, String.class));
        }

        mvc.perform(get(monthly).header("Authorization", web)).andExpect(status().isUnauthorized());
        mvc.perform(get(monthly)).andExpect(status().isUnauthorized());
        mvc.perform(get(monthly).header("Authorization", mcp).param("year", "2024").param("month", "13"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(monthly).header("Authorization", mcp).param("year", "9999").param("month", "12"))
                .andExpect(status().is(422));
        mvc.perform(post("/api/v1/mcp/token").header("Authorization", mcp)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/transactions").header("Authorization", mcp)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/transactions/manual").header("Authorization", mcp)).andExpect(status().isUnauthorized());
    }

    @Test void remoteMcpUsesPkceConsentAndTheAuthenticatedOwnersExactTotals() throws Exception {
        User owner = user(), other = user();
        try {
            UserContext.setCurrentUser(owner);
            captureForCard("remote-income", "TARJETA_CREDITO_BCP", "0011", "250.41", FlowType.INCOME);
            captureForCard("remote-expense", "TARJETA_CREDITO_BCP", "0011", "32.18", FlowType.EXPENSE);
            captureForCard("remote-transfer", "TARJETA_CREDITO_BCP", "0011", "120.00", FlowType.INTERNAL_TRANSFER);
            UserContext.setCurrentUser(other);
            captureForCard("remote-other", "TARJETA_CREDITO_BCP", "0011", "800.00", FlowType.EXPENSE);
        } finally {
            UserContext.clear();
        }
        doReturn(GoogleOAuthToken.builder().user(owner).build()).when(google).exchangeCodeForTokens("synthetic-google");

        var browser = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        var anonymous = send(browser, requestAt("/mcp").GET());
        assertEquals(401, anonymous.statusCode());
        assertTrue(anonymous.headers().firstValue("WWW-Authenticate").orElseThrow()
                .contains("https://fintrack.example.test/.well-known/oauth-protected-resource/mcp"));
        var metadata = send(browser, requestAt("/.well-known/oauth-authorization-server").GET());
        assertEquals(200, metadata.statusCode());
        assertTrue(JsonPath.parse(metadata.body()).read("$.code_challenge_methods_supported", List.class).contains("S256"));
        var resource = send(browser, requestAt("/.well-known/oauth-protected-resource/mcp").GET());
        assertEquals(MCP_RESOURCE, JsonPath.parse(resource.body()).read("$.resource", String.class));

        String verifier = "synthetic-verifier-12345678901234567890123456789012345";
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        String parameters = form(Map.of("response_type", "code", "client_id", "test-chatgpt",
                "redirect_uri", MCP_CALLBACK, "scope", "fintrack.monthly.read offline_access",
                "state", "client-test-state", "code_challenge_method", "S256", "code_challenge", challenge));
        assertEquals(400, send(browser, requestAt("/oauth2/authorize?" + parameters + "&resource=invalid").GET()).statusCode());

        var redirectToGoogle = send(browser, requestAt("/oauth2/authorize?" + parameters
                + "&resource=" + URLEncoder.encode(MCP_RESOURCE, StandardCharsets.UTF_8)).GET());
        assertEquals(302, redirectToGoogle.statusCode());
        String googleState = queryParameter(location(redirectToGoogle), "state");
        var resume = send(browser, requestAt("/api/v1/auth/google/callback?code=synthetic-google&state=" + googleState).GET());
        assertEquals(302, resume.statusCode());
        assertTrue(location(resume).startsWith("/oauth2/authorize?"));
        var consent = send(browser, requestAt(location(resume)).GET());
        assertEquals(200, consent.statusCode());
        var page = org.jsoup.Jsoup.parse(consent.body());
        var consentState = page.selectFirst("input[name=state]");
        assertNotNull(consentState);
        var approval = new java.util.LinkedHashMap<>(Map.of("client_id", "test-chatgpt", "state", consentState.val()));
        var csrf = page.selectFirst("input[name=_csrf]");
        if (csrf != null) approval.put("_csrf", csrf.val());
        var approved = send(browser, formPost("/oauth2/authorize", form(approval)
                + "&scope=fintrack.monthly.read&scope=offline_access"));
        assertEquals(302, approved.statusCode());
        assertEquals("client-test-state", queryParameter(location(approved), "state"));
        String code = queryParameter(location(approved), "code");
        String clientAuth = "Basic " + Base64.getEncoder().encodeToString(
                ("test-chatgpt:" + OAUTH_CLIENT_SECRET).getBytes(StandardCharsets.US_ASCII));
        var grant = Map.of("grant_type", "authorization_code", "code", code, "redirect_uri", MCP_CALLBACK,
                "code_verifier", verifier, "resource", MCP_RESOURCE);
        HttpResponse<String> issued = send(browser, formPost("/oauth2/token", form(grant)).header("Authorization", clientAuth));
        assertEquals(200, issued.statusCode());
        String accessToken = JsonPath.parse(issued.body()).read("$.access_token", String.class);
        assertTrue(accessToken.matches("[A-Za-z0-9_-]{32,200}"), "Unexpected access token encoding or length");
        var auth = mcpAuthorizations.findByToken(accessToken,
                org.springframework.security.oauth2.server.authorization.OAuth2TokenType.ACCESS_TOKEN);
        assertNotNull(auth);
        assertTrue(auth.getAccessToken().isActive());
        assertEquals(owner.getId().toString(), auth.getPrincipalName());
        assertTrue(auth.getAccessToken().getToken().getScopes().contains("fintrack.monthly.read"));
        assertEquals("https://fintrack.example.test", auth.getAccessToken().getClaims().get("iss").toString());
        assertEquals(List.of(MCP_RESOURCE), auth.getAccessToken().getClaims().get("aud"));
        String bearer = "Bearer " + accessToken;

        assertEquals(401, send(browser, requestAt("/api/v1/transactions").header("Authorization", bearer).GET()).statusCode());
        assertEquals(401, send(browser, requestAt("/mcp").header("Authorization", "Bearer " + jwt.generateMcpSummaryToken(owner)).GET()).statusCode());
        var mcpClient = HttpClient.newHttpClient();
        var initialized = send(mcpClient, mcpCall(bearer, """
                {"jsonrpc":"2.0","id":0,"method":"initialize","params":{"protocolVersion":"2025-11-25",
                "capabilities":{},"clientInfo":{"name":"synthetic-client","version":"1.0"}}}
                """));
        assertEquals(200, initialized.statusCode());
        assertEquals("fintrack", JsonPath.parse(initialized.body()).read("$.result.serverInfo.name", String.class));
        var tools = send(mcpClient, mcpCall(bearer, """
                {"jsonrpc":"2.0","id":1,"method":"tools/list","params":{}}
                """));
        assertEquals(200, tools.statusCode());
        assertEquals(List.of("resumen_mensual"), JsonPath.parse(tools.body()).read("$.result.tools[*].name", List.class));
        var summary = send(mcpClient, mcpCall(bearer, """
                {"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"resumen_mensual",
                "arguments":{"anio":2024,"mes":10}}}
                """));
        assertEquals(200, summary.statusCode());
        var result = JsonPath.parse(summary.body());
        assertEquals("250.41", result.read("$.result.structuredContent.ingresos", String.class));
        assertEquals("32.18", result.read("$.result.structuredContent.gastos", String.class));
        assertEquals("120.00", result.read("$.result.structuredContent.transferenciasPropias", String.class));
        assertEquals("218.23", result.read("$.result.structuredContent.flujoNeto", String.class));
        var dashboard = send(browser, requestAt("/api/v1/analytics/period?year=2024&month=10")
                .header("Authorization", "Bearer " + jwt.generateToken(owner)).GET());
        assertEquals(200, dashboard.statusCode());
        var panel = JsonPath.parse(dashboard.body());
        assertEquals(panel.read("$.periodStart", String.class), result.read("$.result.structuredContent.desde", String.class));
        assertEquals(panel.read("$.periodEnd", String.class), result.read("$.result.structuredContent.hasta", String.class));

        String refreshToken = JsonPath.parse(issued.body()).read("$.refresh_token", String.class);
        var refreshed = send(browser, formPost("/oauth2/token", form(Map.of("grant_type", "refresh_token",
                "resource", MCP_RESOURCE, "refresh_token", refreshToken))).header("Authorization", clientAuth));
        assertEquals(200, refreshed.statusCode());
        var refreshedTokens = JsonPath.parse(refreshed.body());
        assertNotEquals(refreshToken, refreshedTokens.read("$.refresh_token", String.class));
        String current = refreshedTokens.read("$.access_token", String.class);
        assertEquals(401, send(browser, requestAt("/mcp").header("Authorization", bearer).GET()).statusCode());
        assertEquals(200, send(browser, formPost("/oauth2/revoke", form(Map.of("token", current)))
                .header("Authorization", clientAuth)).statusCode());
        assertEquals(401, send(browser, requestAt("/mcp").header("Authorization", "Bearer " + current).GET()).statusCode());
        // Spring can invalidate the grant on code replay, so exercise it after the valid grant lifecycle.
        assertEquals(400, send(browser, formPost("/oauth2/token", form(grant)).header("Authorization", clientAuth)).statusCode());
    }

    private HttpRequest.Builder mcpCall(String bearer, String json) {
        return requestAt("/mcp").header("Authorization", bearer)
                .header("Accept", "application/json, text/event-stream")
                .header("Content-Type", "application/json")
                .header("MCP-Protocol-Version", "2025-11-25")
                .POST(HttpRequest.BodyPublishers.ofString(json));
    }

    private HttpRequest.Builder requestAt(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(java.time.Duration.ofSeconds(15));
    }

    private HttpRequest.Builder formPost(String path, String body) {
        return requestAt(path).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body));
    }

    private static HttpResponse<String> send(HttpClient browser, HttpRequest.Builder request) throws Exception {
        return browser.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String form(Map<String, String> values) {
        return values.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
                .collect(java.util.stream.Collectors.joining("&"));
    }

    private static String location(HttpResponse<String> response) {
        return response.headers().firstValue("Location").orElseThrow();
    }

    private static String queryParameter(String location, String name) {
        String query = URI.create(location).getRawQuery();
        assertNotNull(query);
        return java.util.Arrays.stream(query.split("&"))
                .filter(parameter -> parameter.startsWith(name + "="))
                .map(parameter -> URLDecoder.decode(parameter.substring(name.length() + 1), StandardCharsets.UTF_8))
                .findFirst().orElseThrow();
    }

    @Test void analyticsAndMovementDetailsAgreeAtTheEndOfALeapMonth() throws Exception {
        User owner = user();
        var lastMicrosecond = LocalDateTime.of(2024, 2, 29, 23, 59, 59, 999_999_000);
        var midnight = LocalDateTime.of(2024, 3, 1, 0, 0);
        UserContext.setCurrentUser(owner);
        try {
            var lastExpense = request("leap-month-end");
            lastExpense.setTransactionDate(lastMicrosecond);
            lastExpense.setAmount(new BigDecimal("14.25"));
            service.processAndSave(lastExpense);

            var nextExpense = request("next-month-midnight");
            nextExpense.setTransactionDate(midnight);
            nextExpense.setAmount(new BigDecimal("99.75"));
            service.processAndSave(nextExpense);
        } finally {
            UserContext.clear();
        }

        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(jwtAuthFilter).build();
        String authorization = "Bearer " + jwt.generateToken(owner);
        var february = mvc.perform(get("/api/v1/analytics/period").header("Authorization", authorization)
                        .param("year", "2024").param("month", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthlyExpense").value(14.25))
                .andExpect(jsonPath("$.dailyExpenses[0].amount").value(0))
                .andExpect(jsonPath("$.dailyExpenses[28].cumulativeAmount").value(14.25))
                .andExpect(jsonPath("$.largestExpense.amount").value(14.25))
                .andExpect(jsonPath("$.channelBreakdown[0].amount").value(14.25))
                .andExpect(jsonPath("$.categoryBreakdown[0].amount").value(14.25))
                .andExpect(jsonPath("$.topMerchants[0].totalAmount").value(14.25))
                .andExpect(jsonPath("$.periodEnd").value("2024-02-29T23:59:59.999999"))
                .andReturn().getResponse().getContentAsString();

        var bounds = JsonPath.parse(february);
        mvc.perform(get("/api/v1/transactions").header("Authorization", authorization)
                        .param("startDate", bounds.read("$.periodStart", String.class))
                        .param("endDate", bounds.read("$.periodEnd", String.class))
                        .param("merchantName", "Example store").param("flowType", "EXPENSE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].amount").value(14.25));

        mvc.perform(get("/api/v1/analytics/period").header("Authorization", authorization)
                        .param("year", "2024").param("month", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthlyExpense").value(99.75))
                .andExpect(jsonPath("$.dailyExpenses[0].amount").value(99.75))
                .andExpect(jsonPath("$.previousPeriodExpense").value(14.25));
    }

    @Test void gmailImportsOnlySolesAndTracksSkippedReceiptsPerUser() throws Exception {
        User owner = user(), other = user();
        for (User user : List.of(owner, other)) {
            googleTokens.saveAndFlush(GoogleOAuthToken.builder().user(user)
                    .email(user.getEmail()).accessToken("synthetic-access-token")
                    .expiresAt(LocalDateTime.now().plusHours(1)).build());
        }
        String subject = "Aviso de operación: Consumo con Tarjeta de Débito";
        var sentDate = LocalDateTime.of(2026, 10, 1, 12, 0);
        var usd = EmailMessageDto.builder().messageId("synthetic-bcp-usd").from("avisos@bcp.com.pe")
                .subject(subject).sentDate(sentDate).internalDateMs(1790874000000L)
                .body("Tarjeta débito **** 1234 Monto: US$ 50.00 Comercio: TIENDA EJEMPLO Número de operación: 12345678")
                .build();
        var pen = EmailMessageDto.builder().messageId("synthetic-bcp-pen").from("avisos@bcp.com.pe")
                .subject(subject).sentDate(sentDate).internalDateMs(1790874000000L)
                .body("Tarjeta débito **** 1234 Monto: S/ 20.75 Comercio: TIENDA EJEMPLO Número de operación: 87654321")
                .build();
        doAnswer(invocation -> {
            Predicate<String> processed = invocation.getArgument(3);
            Consumer<EmailMessageDto> receive = invocation.getArgument(4);
            for (var message : List.of(usd, pen)) {
                if (!processed.test(message.getMessageId())) receive.accept(message);
            }
            invocation.<GmailApiClient.Scan>getArgument(5).pageComplete().test(null);
            return null;
        }).when(gmail).visitFinancialEmails(anyString(), anyInt(), nullable(Long.class), any(), any(), any());

        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(jwtAuthFilter).build();
        String authorization = "Bearer " + jwt.generateToken(owner);
        mvc.perform(post("/api/v1/emails/sync")).andExpect(status().isUnauthorized());
        verifyNoInteractions(gmail);
        mvc.perform(post("/api/v1/emails/sync").header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.scannedCount").value(2)).andExpect(jsonPath("$.savedCount").value(1))
                .andExpect(jsonPath("$.unsupportedCurrencyCount").value(1))
                .andExpect(jsonPath("$.transactions[0].amount").value(20.75));
        mvc.perform(get("/api/v1/analytics/summary").header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalExpense").value(20.75))
                .andExpect(jsonPath("$.totalTransactions").value(1));
        mvc.perform(post("/api/v1/emails/sync").header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.scannedCount").value(0))
                .andExpect(jsonPath("$.savedCount").value(0)).andExpect(jsonPath("$.unsupportedCurrencyCount").value(0));
        mvc.perform(post("/api/v1/emails/sync").header("Authorization", "Bearer " + jwt.generateToken(other)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.scannedCount").value(2))
                .andExpect(jsonPath("$.savedCount").value(1)).andExpect(jsonPath("$.unsupportedCurrencyCount").value(1));
        var completed = googleTokens.findByUserId(owner.getId()).orElseThrow();
        assertNotNull(completed.getLastSyncedInternalDate());
        assertFalse(completed.getLastSyncFailed());
    }

    @Test void listsOnlyTheOwnersPaymentChannelsAndUsesTheirMetadataInTheLedger() {
        User owner = user(), other = user();
        try {
            UserContext.setCurrentUser(owner);
            var credit = request("owner-card");
            credit.setChannel("TARJETA_CREDITO_INTERBANK");
            var movement = service.processAndSave(credit);
            assertEquals("Crédito Interbank", movement.getPaymentChannel().label());
            var wallet = request("owner-wallet");
            wallet.setChannel("USUARIO_BILLETERA_SINTETICA");
            service.processAndSave(wallet);

            UserContext.setCurrentUser(other);
            var otherCard = request("other-card");
            otherCard.setChannel("TARJETA_DEBITO_BBVA");
            service.processAndSave(otherCard);
            assertEquals(List.of("TARJETA_DEBITO_BBVA"), service.getPaymentChannels().stream()
                    .map(com.store.api.model.enums.ChannelType.Presentation::code).toList());

            UserContext.setCurrentUser(owner);
            assertEquals(List.of("TARJETA_CREDITO_INTERBANK", "USUARIO_BILLETERA_SINTETICA"),
                    service.getPaymentChannels().stream()
                            .map(com.store.api.model.enums.ChannelType.Presentation::code).toList());
        } finally { UserContext.clear(); }
    }

    @Test void correctionsPreserveOriginalEvidenceAndUpdateAllLedgerReadsAcrossPeriods() {
        User owner=user(), other=user(); UserContext.setCurrentUser(owner);
        try {
            var entry=service.processEmailAndSave(request("correction-capture"),"SYN-REF");
            var req=TransactionCorrectionServiceTest.request(); req.setAmount(new BigDecimal("0.10"));
            var result=correction.correct(entry.getId(),req);
            assertEquals(entry.getId(),result.getId()); assertEquals(entry.getTransactionHash(),result.getTransactionHash());
            assertEquals("SYN-REF",transactions.findById(entry.getId()).orElseThrow().getOperationReference());
            assertEquals(1,transactions.countByUserId(owner.getId()));
            assertEquals(new BigDecimal("0.10"),analytics.getSummary().getTotalIncome());
            assertEquals(BigDecimal.ZERO,analytics.getSummary().getTotalExpense());
            assertEquals(new BigDecimal("0.10"),analytics.getPeriodAnalytics(2026,9).getMonthlyIncome());
            assertEquals(BigDecimal.ZERO,analytics.getPeriodAnalytics(2026,10).getMonthlyExpense());
            assertEquals(0,service.getTransactions(null,null,FlowType.EXPENSE,null,org.springframework.data.domain.PageRequest.of(0,10)).getTotalElements());
            String csv=new String(service.exportTransactionsCsv(null,null,null,null,null,null,null,null),java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(csv.contains("0.10"));
            var history=correction.history(entry.getId(),0); assertEquals(1,history.getEntries().size());
            assertEquals(entry.getAmount(),history.getEntries().getFirst().getBeforeAmount());
            correction.correct(entry.getId(),req); assertEquals(1,correction.history(entry.getId(),0).getEntries().size());
            var stale=TransactionCorrectionServiceTest.request();
            assertEquals(409,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->correction.correct(entry.getId(),stale)).getStatusCode().value());
            req.setRequestId(UUID.randomUUID().toString()); req.setExpectedRevision(history.getRevision()); req.setFlowType(FlowType.INTERNAL_TRANSFER);
            correction.correct(entry.getId(),req);
            assertEquals(BigDecimal.ZERO,analytics.getSummary().getTotalIncome()); assertEquals(BigDecimal.ZERO,analytics.getSummary().getTotalExpense());
            assertEquals(2,correction.history(entry.getId(),0).getEntries().size());
            UserContext.setCurrentUser(other);
            assertEquals(404,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->correction.history(entry.getId(),0)).getStatusCode().value());
            assertEquals(404,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->correction.correct(entry.getId(),req)).getStatusCode().value());
        } finally { UserContext.clear(); }
    }

    @Test void competingCorrectionsSerializeAndOnlyOneReviewedRevisionWins() throws Exception {
        User owner=user(); UserContext.setCurrentUser(owner);
        var entry=manual.create(manualRequest()); UserContext.clear();
        var pool=Executors.newFixedThreadPool(2); var start=new CountDownLatch(1);
        try {
            var task=(java.util.concurrent.Callable<Integer>)()->{
                UserContext.setCurrentUser(owner);
                try { start.await(); correction.correct(entry.getId(),TransactionCorrectionServiceTest.request()); return 200; }
                catch(org.springframework.web.server.ResponseStatusException failure) { return failure.getStatusCode().value(); }
                finally { UserContext.clear(); }
            };
            var first=pool.submit(task); var second=pool.submit(task); start.countDown();
            assertEquals(List.of(200,409),java.util.stream.Stream.of(first.get(20,TimeUnit.SECONDS),second.get(20,TimeUnit.SECONDS)).sorted().toList());
            UserContext.setCurrentUser(owner); assertEquals(1,correction.history(entry.getId(),0).getEntries().size());
        } finally { UserContext.clear(); pool.shutdownNow(); }
    }

    @Test void correctionsInvalidateOldReconciliationReviewsEvenIfFinancialValuesAreRestored() {
        User owner=user(); UserContext.setCurrentUser(owner);
        try {
            var entry=manual.create(manualRequest()); var capture=service.processEmailAndSave(request("correction-review"),"SYN-REF");
            var old=reviewed(manual.preview(entry.getId()),0);
            var req=TransactionCorrectionServiceTest.request(); correction.correct(capture.getId(),req);
            req.setExpectedRevision(correction.history(capture.getId(),0).getRevision()); req.setRequestId(UUID.randomUUID().toString());
            req.setAmount(capture.getAmount()); req.setFlowType(capture.getFlowType()); req.setTransactionDate(capture.getTransactionDate());
            correction.correct(capture.getId(),req);
            assertEquals(409,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->manual.reconcile(entry.getId(),old)).getStatusCode().value());
            manual.reconcile(entry.getId(),reviewed(manual.preview(entry.getId()),0));
            assertFalse(correction.history(capture.getId(),0).isEditable());
            req.setExpectedRevision(correction.history(capture.getId(),0).getRevision()); req.setRequestId(UUID.randomUUID().toString()); req.setAmount(new BigDecimal("1.00"));
            assertEquals(409,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->correction.correct(capture.getId(),req)).getStatusCode().value());
            assertEquals(409,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->correction.correct(entry.getId(),TransactionCorrectionServiceTest.request())).getStatusCode().value());
        } finally { UserContext.clear(); }
    }

    private com.store.api.model.dto.transaction.ManualTransactionRequest manualRequest() {
        var req = ManualTransactionServiceTest.request(); req.setRequestId(UUID.randomUUID().toString());
        req.setAmount(new BigDecimal("2.30")); req.setTransactionDate(LocalDateTime.of(2026,10,1,12,0)); return req;
    }
    private com.store.api.model.dto.transaction.ManualReconciliationRequest reviewed(
            com.store.api.model.dto.transaction.ManualReconciliationPreview preview, int index) {
        var result = new com.store.api.model.dto.transaction.ManualReconciliationRequest();
        result.setCapturedId(preview.getCandidates().get(index).getTransaction().getId());
        result.setExpiresAt(preview.getExpiresAt()); result.setPreviewToken(preview.getCandidates().get(index).getPreviewToken()); return result;
    }

    @Test void manualCreationHasPrivateDecimalIdentityAndDoesNotMarkPhoneReception() {
        User owner=user(), other=user(); UserContext.setCurrentUser(owner);
        try {
            var req=manualRequest(); req.setAmount(new BigDecimal("0.10"));
            var first=manual.create(req); var again=manual.create(req);
            assertEquals(first.getId(),again.getId()); assertEquals(1,transactions.countByUserId(owner.getId()));
            assertTrue(users.findLastPhoneReceivedAt(owner.getId()).isEmpty());
            assertEquals(new BigDecimal("0.10"),transactions.sumAmountByFlowType(FlowType.EXPENSE,owner.getId()));
            req.setAmount(new BigDecimal("0.11"));
            assertEquals(409,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->manual.create(req)).getStatusCode().value());
            UserContext.setCurrentUser(other); req.setAmount(new BigDecimal("0.10"));
            assertNotEquals(first.getId(),manual.create(req).getId());
            assertEquals(404,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->manual.status(first.getId())).getStatusCode().value());
        } finally { UserContext.clear(); }
    }

    @Test void reconciliationPreservesAuditAndExcludesManualFromAllFinancialReadsUntilUndo() {
        User owner=user(); UserContext.setCurrentUser(owner);
        try {
            var req=manualRequest(); req.setContactName("Synthetic manual only");
            var entry=manual.create(req); var capture=service.processEmailAndSave(request("manual-capture"),"OP-123");
            assertEquals(new BigDecimal("4.60"),analytics.getSummary().getTotalExpense());
            var preview=manual.preview(entry.getId()); assertEquals(1,preview.getCandidates().size());
            var command=reviewed(preview,0); assertEquals(capture.getId(),manual.reconcile(entry.getId(),command).getId());
            assertEquals(capture.getId(),manual.reconcile(entry.getId(),command).getId());
            assertEquals(new BigDecimal("2.30"),analytics.getSummary().getTotalExpense());
            assertEquals(1,transactions.countByUserId(owner.getId()));
            var period=analytics.getPeriodAnalytics(2026,10);
            assertEquals(new BigDecimal("2.30"),period.getMonthlyExpense());
            assertEquals(1,period.getTotalMovements());
            assertEquals(1,period.getCategoryBreakdown().getFirst().getCount());
            assertEquals(1,period.getTopMerchants().size());
            assertEquals("Example store",period.getLargestExpense().getMerchantName());
            var page=service.getTransactions(null,null,null,null,org.springframework.data.domain.PageRequest.of(0,10));
            assertEquals(1,page.getTotalElements()); assertEquals(capture.getId(),page.getContent().getFirst().getId());
            assertEquals(1,service.getPendingTransactions(com.store.api.model.enums.PendingReason.ALL,org.springframework.data.domain.PageRequest.of(0,10)).getTotalElements());
            String csv=new String(service.exportTransactionsCsv(null,null,null,null,null,null,null,null),java.nio.charset.StandardCharsets.UTF_8);
            assertFalse(csv.contains("Synthetic manual only")); assertTrue(csv.contains("Example store"));
            var state=manual.status(capture.getId()); assertEquals(entry.getId(),state.getManual().getId());
            assertNotNull(state.getReconciledAt()); assertEquals(entry.getAmount(),state.getManual().getAmount());
            assertEquals("OP-123",transactions.findById(capture.getId()).orElseThrow().getOperationReference());
            var targetCategory=categories.saveAndFlush(com.store.api.model.entity.Category.builder().user(owner).name("Synthetic category").build());
            var rule=rules.saveAndFlush(com.store.api.model.entity.ClassificationRule.builder().user(owner).category(targetCategory)
                    .matchText("Synthetic manual only").enabled(true).priority(1).build());
            assertTrue(ruleHistory.preview(rule.getId()).getTransactions().isEmpty());
            var categoryEdit=new com.store.api.model.dto.transaction.TransactionClassificationRequest(); categoryEdit.setCategory("Synthetic category");
            assertEquals(409,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.updateClassification(entry.getId(),categoryEdit)).getStatusCode().value());
            manual.undo(entry.getId(),capture.getId(),1); manual.undo(entry.getId(),capture.getId(),1);
            assertEquals(new BigDecimal("4.60"),analytics.getSummary().getTotalExpense());
            assertEquals(409,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->manual.reconcile(entry.getId(),command)).getStatusCode().value());
            manual.reconcile(entry.getId(),reviewed(manual.preview(entry.getId()),0));
            assertEquals(409,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->manual.undo(entry.getId(),capture.getId(),1)).getStatusCode().value());
            assertEquals(new BigDecimal("2.30"),analytics.getSummary().getTotalExpense());
        } finally { UserContext.clear(); }
    }

    @Test void reconciliationReviewRejectsTamperingExpiryChangedFieldsAndForeignIds() {
        User owner=user(), other=user(); UserContext.setCurrentUser(owner);
        try {
            var entry=manual.create(manualRequest()); var capture=service.processAndSave(request("review-capture"));
            var preview=manual.preview(entry.getId()); var command=reviewed(preview,0); command.setPreviewToken("0".repeat(64));
            assertEquals(409,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->manual.reconcile(entry.getId(),command)).getStatusCode().value());
            command.setPreviewToken(preview.getCandidates().getFirst().getPreviewToken()); command.setExpiresAt(1L);
            assertEquals(409,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->manual.reconcile(entry.getId(),command)).getStatusCode().value());
            command.setExpiresAt(preview.getExpiresAt());
            var category=categories.saveAndFlush(com.store.api.model.entity.Category.builder().user(owner).name("Changed review").build());
            var change=new com.store.api.model.dto.transaction.TransactionClassificationRequest();change.setCategory(category.getName());
            service.updateClassification(capture.getId(),change);
            assertEquals(409,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->manual.reconcile(entry.getId(),command)).getStatusCode().value());
            UserContext.setCurrentUser(other);var foreign=service.processAndSave(request("review-capture"));UserContext.setCurrentUser(owner);
            command.setCapturedId(foreign.getId());
            assertEquals(404,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->manual.reconcile(entry.getId(),command)).getStatusCode().value());
            assertNull(manual.status(entry.getId()).getCaptured());
        } finally { UserContext.clear(); }
    }

    @Test void reconciliationUsesCaptureDateWithoutRewritingTheOriginalManualMonth() {
        User owner=user(); UserContext.setCurrentUser(owner);
        try {
            var req=manualRequest(); req.setFlowType(FlowType.INCOME);req.setTransactionDate(LocalDateTime.of(2026,8,31,22,0));
            var entry=manual.create(req);var sync=request("cross-month");sync.setFlowType(FlowType.INCOME);sync.setTransactionDate(LocalDateTime.of(2026,9,1,8,0));
            var capture=service.processEmailAndSave(sync,null);
            manual.reconcile(entry.getId(),reviewed(manual.preview(entry.getId()),0));
            assertEquals(0,analytics.getPeriodAnalytics(2026,8).getMonthlyIncome().signum());
            assertEquals(new BigDecimal("2.30"),analytics.getPeriodAnalytics(2026,9).getMonthlyIncome());
            assertEquals(req.getTransactionDate(),manual.status(capture.getId()).getManual().getTransactionDate());
            assertEquals(0,analytics.getSummary().getTotalExpense().signum());
        } finally { UserContext.clear(); }
    }

    @Test void concurrentManualRequestsAndReconciliationsCannotCountTheSameIntentTwice() throws Exception {
        User owner=user();var req=manualRequest();
        try (ExecutorService executor=Executors.newFixedThreadPool(2)) {
            var tasks=List.of(0,1).stream().map(i->executor.submit(()->{
                UserContext.setCurrentUser(owner);try{return manual.create(req).getId();}finally{UserContext.clear();}
            })).toList();
            assertEquals(tasks.get(0).get(20,TimeUnit.SECONDS),tasks.get(1).get(20,TimeUnit.SECONDS));
        }
        UserContext.setCurrentUser(owner);
        Long first,second,captured;
        com.store.api.model.dto.transaction.ManualReconciliationRequest a,b;
        try {
            first=manual.create(req).getId();second=manual.create(manualRequest()).getId();captured=service.processAndSave(request("shared-capture")).getId();
            a=reviewed(manual.preview(first),0);b=reviewed(manual.preview(second),0);
        } finally {UserContext.clear();}
        try (ExecutorService executor=Executors.newFixedThreadPool(2)) {
            var f1=executor.submit(()->reconcileOutcome(owner,first,a));var f2=executor.submit(()->reconcileOutcome(owner,second,b));
            assertEquals(1,f1.get(20,TimeUnit.SECONDS)+f2.get(20,TimeUnit.SECONDS));
        }
        assertEquals(2,transactions.countByUserId(owner.getId()));
        assertEquals(new BigDecimal("4.60"),transactions.sumAmountByFlowType(FlowType.EXPENSE,owner.getId()));
    }

    private int reconcileOutcome(User owner,Long id,com.store.api.model.dto.transaction.ManualReconciliationRequest request) {
        UserContext.setCurrentUser(owner);
        try {manual.reconcile(id,request);return 1;}
        catch(org.springframework.web.server.ResponseStatusException failure){assertEquals(409,failure.getStatusCode().value());return 0;}
        finally{UserContext.clear();}
    }


    @Test void syncMetadataCannotMoveCursorBackwardOrOverwriteItWithStatus() {
        User owner = user();
        googleTokens.saveAndFlush(com.store.api.model.entity.GoogleOAuthToken.builder().user(owner)
                .email(owner.getEmail()).accessToken("synthetic-access-token")
                .expiresAt(LocalDateTime.now().plusHours(1)).build());
        UserContext.setCurrentUser(owner);
        try {
            google.updateLastSyncedInternalDate(200L);
            google.updateLastSyncedInternalDate(100L);
            google.recordSyncResult(true);
            google.recordSyncResult(false, com.store.api.model.enums.EmailSyncFailure.PROCESSING);
            var token = googleTokens.findByUserId(owner.getId()).orElseThrow();
            assertEquals(200L, token.getLastSyncedInternalDate());
            assertTrue(token.getLastSyncFailed());
            assertNotNull(token.getLastSuccessfulSyncAt());
            assertNotNull(token.getLastSyncAttemptAt());
            assertEquals(com.store.api.model.enums.EmailSyncFailure.PROCESSING, token.getLastSyncFailureCode());
            var successfulAt = token.getLastSuccessfulSyncAt();
            google.recordSyncResult(true);
            var recovered = googleTokens.findByUserId(owner.getId()).orElseThrow();
            assertFalse(recovered.getLastSyncFailed());
            assertNull(recovered.getLastSyncFailureCode());
            assertFalse(recovered.getLastSuccessfulSyncAt().isBefore(successfulAt));
            var transaction = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
            var future = java.time.Instant.now().plusSeconds(60).truncatedTo(java.time.temporal.ChronoUnit.MICROS);
            transaction.executeWithoutResult(status -> {
                googleTokens.recordSyncResult(owner.getId(), true, future, com.store.api.model.enums.EmailSyncFailure.RATE_LIMITED);
                googleTokens.recordSyncResult(owner.getId(), false, future.minusSeconds(1), null);
            });
            var ordered = googleTokens.findByUserId(owner.getId()).orElseThrow();
            assertEquals(com.store.api.model.enums.EmailSyncFailure.RATE_LIMITED, ordered.getLastSyncFailureCode());
            assertTrue(ordered.getLastSyncFailed());
            assertEquals(future.truncatedTo(java.time.temporal.ChronoUnit.MICROS),
                    ordered.getLastSyncAttemptAt().truncatedTo(java.time.temporal.ChronoUnit.MICROS));
        } finally { UserContext.clear(); }
    }

    @Test void gmailCheckpointPersistsAcrossTransactionsAndRejectsStaleOrCrossUserWrites() {
        User owner = user();
        User other = user();
        googleTokens.saveAndFlush(com.store.api.model.entity.GoogleOAuthToken.builder().user(owner)
                .email(owner.getEmail()).accessToken("synthetic-access-token")
                .expiresAt(LocalDateTime.now().plusHours(1)).build());
        UserContext.setCurrentUser(owner);
        try {
            var initial = google.getGmailScan().orElseThrow();
            var deadline = java.time.Instant.now().plusSeconds(300).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
            var saved = new com.store.api.service.auth.GoogleOAuthService.GmailScan(
                    initial.tokenId(), 1000L, "synthetic-page", 20, deadline, 1);
            google.saveGmailScan(initial, saved, null);
            assertEquals(saved, google.getGmailScan().orElseThrow());
            assertTrue(google.getStatus().isSyncPending());
            assertEquals(deadline, google.getStatus().getSyncRetryAt());
            assertTrue(google.getLastSyncedInternalDate().isEmpty());
            google.recordSyncResult(false, com.store.api.model.enums.EmailSyncFailure.RATE_LIMITED);
            google.recordSyncProgress(initial.tokenId());
            var progress = google.getStatus();
            assertFalse(progress.isLastSyncFailed());
            assertNull(progress.getLastSyncFailureCode());
            assertNotNull(progress.getLastSyncAttemptAt());
            assertNull(progress.getLastSuccessfulSyncAt());
            assertThrows(IllegalStateException.class, () -> google.saveGmailScan(initial, initial, 1000L));

            UserContext.setCurrentUser(other);
            assertTrue(google.getGmailScan().isEmpty());
            assertThrows(IllegalStateException.class, () -> google.saveGmailScan(saved, initial, 1000L));

            UserContext.setCurrentUser(owner);
            google.saveGmailScan(saved, initial, 1000L);
            assertEquals(initial, google.getGmailScan().orElseThrow());
            assertEquals(1000L, google.getLastSyncedInternalDate().orElseThrow());
            assertFalse(google.getStatus().isSyncPending());
        } finally { UserContext.clear(); }
    }

    @Test void phoneReceptionTracksAcceptedRetriesButNotEmailOrInvalidBatches() {
        User owner = user();
        User other = user();
        UserContext.setCurrentUser(owner);
        try {
            var req = request("reception");
            service.processEmailAndSave(req, null);
            assertTrue(users.findLastPhoneReceivedAt(owner.getId()).isEmpty());
            service.processAndSave(req);
            var first = users.findLastPhoneReceivedAt(owner.getId()).orElseThrow();
            service.processBatch(List.of(req));
            var second = users.findLastPhoneReceivedAt(owner.getId()).orElseThrow();
            assertFalse(second.isBefore(first));
            assertTrue(users.findLastPhoneReceivedAt(other.getId()).isEmpty());
            var invalid = request("invalid-reception"); invalid.setAmount(new BigDecimal("-1"));
            assertThrows(jakarta.validation.ConstraintViolationException.class, () -> service.processBatch(List.of(req, invalid)));
            assertEquals(second, users.findLastPhoneReceivedAt(owner.getId()).orElseThrow());
            owner.setFullName("Synthetic updated profile");
            users.saveAndFlush(owner);
            assertEquals(second, users.findLastPhoneReceivedAt(owner.getId()).orElseThrow());
            var contradictory = request("contradictory-reception");
            contradictory.setOperationType(com.store.api.model.enums.OperationType.OWN_CARD_PAYMENT);
            var valid = request("rolled-back-reception");
            assertThrows(org.springframework.web.server.ResponseStatusException.class,
                    () -> service.processBatch(List.of(valid, contradictory)));
            assertEquals(second, users.findLastPhoneReceivedAt(owner.getId()).orElseThrow());
            assertFalse(transactions.existsByTransactionHashAndUser(valid.getTransactionHash(), owner));
            assertEquals(com.store.api.model.enums.CaptureOrigin.EMAIL,
                    transactions.findByTransactionHashAndUser(req.getTransactionHash(), owner).orElseThrow().getCaptureOrigin());
        } finally { UserContext.clear(); }
    }

    @Test void concurrentRetriesKeepOneMovementAndOneRawLogPerUser() throws Exception {
        User owner = user();
        User other = user();
        long before = rawLogs.count();
        CountDownLatch ready = new CountDownLatch(4);
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(4)) {
            var futures = java.util.stream.IntStream.range(0, 4).mapToObj(i -> executor.submit(() -> {
                UserContext.setCurrentUser(owner);
                try {
                    ready.countDown();
                    assertTrue(start.await(10, TimeUnit.SECONDS));
                    return service.processAndSave(request("concurrent-retry")).getId();
                } finally { UserContext.clear(); }
            })).toList();
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            Long id = futures.getFirst().get(20, TimeUnit.SECONDS);
            for (Future<Long> result : futures) assertEquals(id, result.get(20, TimeUnit.SECONDS));
            assertEquals(1, transactions.countByUserId(owner.getId()));
            assertEquals(before + 1, rawLogs.count());
            UserContext.setCurrentUser(other);
            try { assertNotEquals(id, service.processAndSave(request("concurrent-retry")).getId()); }
            finally { UserContext.clear(); }
            assertEquals(1, transactions.countByUserId(other.getId()));
            var evidence = rawLogs.findAll().stream()
                    .filter(raw -> raw.getTransaction() != null
                            && raw.getTransaction().getId().equals(id)).toList();
            assertEquals(1, evidence.size());
            assertEquals(owner.getId(), evidence.getFirst().getUser().getId());
            assertEquals(before + 2, rawLogs.count());
        }
    }

    @Test void overlappingBatchesUseConsistentLockOrderAndInvalidAmountsNeverPersist() throws Exception {
        User owner = user();
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> batch(owner, List.of(request("a"), request("b"))));
            var second = executor.submit(() -> batch(owner, List.of(request("b"), request("a"))));
            first.get(20, TimeUnit.SECONDS); second.get(20, TimeUnit.SECONDS);
        }
        assertEquals(2, transactions.countByUserId(owner.getId()));
        UserContext.setCurrentUser(owner);
        try {
            var invalid = request("invalid"); invalid.setAmount(new BigDecimal("1.001"));
            assertThrows(jakarta.validation.ConstraintViolationException.class, () -> service.processAndSave(invalid));
            assertEquals(2, transactions.countByUserId(owner.getId()));
        } finally { UserContext.clear(); }
    }

    private void batch(User owner, List<TransactionSyncRequest> requests) {
        UserContext.setCurrentUser(owner);
        try { service.processBatch(requests); } finally { UserContext.clear(); }
    }
    private User user() { return users.saveAndFlush(User.builder().email(UUID.randomUUID() + "@example.test").build()); }
    private TransactionSyncRequest request(String hash) {
        var request = new TransactionSyncRequest();
        request.setAmount(new BigDecimal("2.30")); request.setFlowType(FlowType.EXPENSE);
        request.setContactName("Example store"); request.setChannel("TEST");
        request.setTransactionDate(LocalDateTime.of(2026, 10, 1, 12, 0));
        request.setTransactionHash(hash); request.setRawNotificationText("Synthetic financial confirmation");
        return request;
    }
}
