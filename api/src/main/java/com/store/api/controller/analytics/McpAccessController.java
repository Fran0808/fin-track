package com.store.api.controller.analytics;

import com.store.api.config.security.UserContext;
import com.store.api.service.analytics.AnalyticsService;
import com.store.api.service.auth.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;

@RestController
@RequiredArgsConstructor
public class McpAccessController {
    public static final String MONTHLY_SUMMARY_PATH = "/api/v1/mcp/monthly-summary";

    private final JwtService jwtService;
    private final AnalyticsService analyticsService;

    @PostMapping("/api/v1/mcp/token")
    public ResponseEntity<McpToken> issueToken() {
        String token = jwtService.generateMcpSummaryToken(UserContext.requireCurrentUser());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new McpToken(token, JwtService.MCP_TOKEN_TTL_SECONDS));
    }

    @GetMapping(MONTHLY_SUMMARY_PATH)
    public ResponseEntity<MonthlySummary> getMonthlySummary(
            @RequestParam(required = false) Integer year, @RequestParam(required = false) Integer month) {
        if (year == null || year < 2001 || year > 9999 || month == null || month < 1 || month > 12) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid year or month");
        }

        var period = analyticsService.getPeriodAnalytics(year, month);
        if (period.getPeriodEnd().isBefore(period.getPeriodStart())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Future month");
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new MonthlySummary(
                period.getPeriodStart(), period.getPeriodEnd(), "PEN",
                period.getMonthlyIncome().setScale(2).toPlainString(),
                period.getMonthlyExpense().setScale(2).toPlainString(),
                period.getInternalTransfersAmount().setScale(2).toPlainString()));
    }

    public record McpToken(String token, int expiresIn) {}

    public record MonthlySummary(LocalDateTime periodStart, LocalDateTime periodEnd, String currency,
                                 String monthlyIncome, String monthlyExpense, String internalTransfersAmount) {}
}
