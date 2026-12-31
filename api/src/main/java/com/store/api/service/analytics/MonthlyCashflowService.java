package com.store.api.service.analytics;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class MonthlyCashflowService {
    private final AnalyticsService analytics;

    public MonthlySummary read(Integer year, Integer month) {
        if (year == null || year < 2001 || year > 9999 || month == null || month < 1 || month > 12) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid year or month");
        }
        var period = analytics.getPeriodAnalytics(year, month);
        if (period.getPeriodEnd().isBefore(period.getPeriodStart())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Future month");
        }
        return new MonthlySummary(period.getPeriodStart(), period.getPeriodEnd(), "PEN",
                period.getMonthlyIncome().setScale(2).toPlainString(),
                period.getMonthlyExpense().setScale(2).toPlainString(),
                period.getInternalTransfersAmount().setScale(2).toPlainString());
    }

    public record MonthlySummary(LocalDateTime periodStart, LocalDateTime periodEnd, String currency,
                                 String monthlyIncome, String monthlyExpense, String internalTransfersAmount) {}
}
