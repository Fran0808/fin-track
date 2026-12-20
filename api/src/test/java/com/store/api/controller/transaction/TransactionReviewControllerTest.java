package com.store.api.controller.transaction;

import com.store.api.config.GlobalExceptionHandler;
import com.store.api.model.enums.FlowType;
import com.store.api.model.enums.PendingReason;
import com.store.api.model.dto.transaction.TransactionResponse;
import com.store.api.service.transaction.TransactionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class TransactionReviewControllerTest {
    private final TransactionService service = mock(TransactionService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TransactionController(service))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @Test void listingAddsFilterTotalsWithoutChangingPaginationFields() throws Exception {
        var page = new com.store.api.model.dto.transaction.TransactionPageResponse(
                new PageImpl<>(List.of(TransactionResponse.builder().id(1L).amount(new BigDecimal("0.10")).build()),
                        PageRequest.of(1, 1), 12),
                new com.store.api.model.dto.transaction.TransactionFilterSummary(
                        new BigDecimal("123.45"), new BigDecimal("987.65"), new BigDecimal("42.10")));
        when(service.getTransactions(isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), any())).thenReturn(page);
        mvc.perform(get("/api/v1/transactions").param("page", "1").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.totalElements").value(12)).andExpect(jsonPath("$.number").value(1))
                .andExpect(jsonPath("$.summary.totalExpense").value(123.45))
                .andExpect(jsonPath("$.summary.totalIncome").value(987.65))
                .andExpect(jsonPath("$.summary.internalTransfersAmount").value(42.10));
    }


    @ParameterizedTest @EnumSource(PendingReason.class)
    void listingAndExportForwardTheSameCombinedFilters(PendingReason reason) throws Exception {
        LocalDateTime start = LocalDateTime.parse("2026-09-01T00:00:00");
        LocalDateTime end = LocalDateTime.parse("2026-10-24T23:59:59");
        when(service.getTransactions(eq(start), eq(end), eq(FlowType.EXPENSE), eq("CINE"),
                isNull(), eq("YAPE"), eq(new BigDecimal("0.00")), isNull(), eq(reason), isNull(), isNull(), isNull(), any()))
                .thenReturn(Page.empty(PageRequest.of(1, 10)));
        when(service.exportTransactionsCsv(eq(start), eq(end), eq(FlowType.EXPENSE), eq("CINE"),
                isNull(), eq("YAPE"), eq(new BigDecimal("0.00")), isNull(), eq(reason), isNull(), isNull(), isNull()))
                .thenReturn("ID,Fecha\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        for (String path : new String[]{"/api/v1/transactions", "/api/v1/transactions/export"}) {
            mvc.perform(get(path).param("startDate", start.toString()).param("endDate", end.toString())
                    .param("flowType", "EXPENSE").param("search", "CINE")
                    .param("channel", "YAPE").param("minAmount", "0.00").param("pendingReason", reason.name()).param("page", "1"))
                    .andExpect(status().isOk()).andExpect(header().string("X-Fintrack-Review-Filter", reason.name()));
        }
        verify(service).getTransactions(eq(start), eq(end), eq(FlowType.EXPENSE), eq("CINE"),
                isNull(), eq("YAPE"), eq(new BigDecimal("0.00")), isNull(), eq(reason), isNull(), isNull(), isNull(),
                argThat(page -> page.getPageNumber() == 1 && page.getSort().getOrderFor("id").isDescending()));
        verify(service).exportTransactionsCsv(start, end, FlowType.EXPENSE, "CINE", null, "YAPE", new BigDecimal("0.00"), null, reason, null, null, null);
    }

    @Test void merchantFilterIsForwardedAndAcknowledgedForListingAndCsv() throws Exception {
        when(service.getTransactions(isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), eq("Exact Shop"), isNull(), isNull(), any())).thenReturn(Page.empty(PageRequest.of(0, 10)));
        when(service.exportTransactionsCsv(isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), eq("Exact Shop"), isNull(), isNull())).thenReturn(new byte[0]);
        for (String path : new String[]{"/api/v1/transactions", "/api/v1/transactions/export"}) {
            mvc.perform(get(path).param("merchantName", "Exact Shop")).andExpect(status().isOk())
                    .andExpect(header().string("X-Fintrack-Merchant-Filter", "APPLIED"));
        }
        verify(service).getTransactions(isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), eq("Exact Shop"), isNull(), isNull(), any());
        verify(service).exportTransactionsCsv(null, null, null, null, null, null, null, null, null, "Exact Shop", null, null);
    }

    @ParameterizedTest @org.junit.jupiter.params.provider.ValueSource(strings = {"Ocio", ""})
    void categoryGroupIsForwardedIncludingUncategorized(String group) throws Exception {
        when(service.getTransactions(isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), isNull(), eq(group), isNull(), any())).thenReturn(Page.empty(PageRequest.of(0, 10)));
        when(service.exportTransactionsCsv(isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), isNull(), eq(group), isNull())).thenReturn(new byte[0]);
        for (String path : new String[]{"/api/v1/transactions", "/api/v1/transactions/export"}) {
            mvc.perform(get(path).param("categoryGroup", group)).andExpect(status().isOk())
                    .andExpect(header().string("X-Fintrack-Category-Filter", "APPLIED"));
        }
        verify(service).getTransactions(isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), isNull(), eq(group), isNull(), any());
        verify(service).exportTransactionsCsv(null, null, null, null, null, null, null, null, null, null, group, null);
    }

    @Test void forwardsAllowlistedAmountSortAndRejectsUnknownSort() throws Exception {
        when(service.getTransactions(isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), any())).thenReturn(Page.empty(PageRequest.of(0, 10)));
        mvc.perform(get("/api/v1/transactions").param("sort", "amount,desc")).andExpect(status().isOk());
        verify(service).getTransactions(isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                argThat(page -> page.getSort().getOrderFor("amount") != null
                        && page.getSort().getOrderFor("amount").isDescending()));

        mvc.perform(get("/api/v1/transactions").param("sort", "unknown,desc")).andExpect(status().isBadRequest());
    }

    @Test void rejectsUnknownReviewReasonsBeforeQuerying() throws Exception {
        for (String path : new String[]{"/api/v1/transactions", "/api/v1/transactions/export"}) {
            mvc.perform(get(path).param("pendingReason", "INVALID")).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }

    @Test void omittedReviewFilterPreservesOrdinaryListing() throws Exception {
        when(service.getTransactions(isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), any())).thenReturn(Page.empty(PageRequest.of(0, 10)));
        mvc.perform(get("/api/v1/transactions")).andExpect(status().isOk())
                .andExpect(header().string("X-Fintrack-Review-Filter", "NONE"))
                .andExpect(header().string("X-Fintrack-Card-Filter", "NONE"));
    }

    @Test void rejectsCardLabelsLongerThanStoredValues() throws Exception {
        for (String path : new String[]{"/api/v1/transactions", "/api/v1/transactions/export"}) {
            mvc.perform(get(path).param("cardLast4", "01234567890")).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }

    @Test void listingAndClassificationExposeCategoryWithoutRetiredMetadata() throws Exception {
        var movement = TransactionResponse.builder().id(1L).category("Ocio").amount(new BigDecimal("12.34")).build();
        when(service.getTransactions(isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), any())).thenReturn(new PageImpl<>(List.of(movement), PageRequest.of(0, 10), 1));
        when(service.updateClassification(eq(1L), any())).thenReturn(movement);
        mvc.perform(get("/api/v1/transactions"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].category").value("Ocio"))
                .andExpect(jsonPath("$.content[0].tags").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.content[0].notes").doesNotHaveJsonPath());
        mvc.perform(patch("/api/v1/transactions/1/classification").contentType(MediaType.APPLICATION_JSON)
                .content("{\"category\":\"Ocio\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.category").value("Ocio"))
                .andExpect(jsonPath("$.tags").doesNotHaveJsonPath()).andExpect(jsonPath("$.notes").doesNotHaveJsonPath());
        verify(service).updateClassification(eq(1L), argThat(request -> "Ocio".equals(request.getCategory())));
    }
}
