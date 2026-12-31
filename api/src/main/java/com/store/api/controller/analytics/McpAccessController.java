package com.store.api.controller.analytics;

import com.store.api.config.security.UserContext;
import com.store.api.service.analytics.MonthlyCashflowService;
import com.store.api.service.analytics.MonthlyCashflowService.MonthlySummary;
import com.store.api.service.auth.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class McpAccessController {
    public static final String MONTHLY_SUMMARY_PATH = "/api/v1/mcp/monthly-summary";

    private final JwtService jwtService;
    private final MonthlyCashflowService cashflow;

    @PostMapping("/api/v1/mcp/token")
    public ResponseEntity<McpToken> issueToken() {
        String token = jwtService.generateMcpSummaryToken(UserContext.requireCurrentUser());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new McpToken(token, JwtService.MCP_TOKEN_TTL_SECONDS));
    }

    @GetMapping(MONTHLY_SUMMARY_PATH)
    public ResponseEntity<MonthlySummary> getMonthlySummary(
            @RequestParam(required = false) Integer year, @RequestParam(required = false) Integer month) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cashflow.read(year, month));
    }

    public record McpToken(String token, int expiresIn) {}
}
