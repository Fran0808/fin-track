package com.store.api.controller.transaction;

import com.store.api.model.dto.transaction.TransactionClassificationRequest;
import com.store.api.model.dto.transaction.TransactionResponse;
import com.store.api.model.dto.transaction.TransactionSyncRequest;
import com.store.api.model.enums.FlowType;
import com.store.api.model.enums.ChannelType;
import com.store.api.model.enums.PendingReason;
import com.store.api.service.transaction.TransactionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/transactions")
@RequiredArgsConstructor
public class TransactionController {

    private static final Map<String, Sort> ALLOWED_SORTS = Map.of(
            "transactionDate,desc", Sort.by(Sort.Order.desc("transactionDate"), Sort.Order.desc("id")),
            "transactionDate,asc", Sort.by(Sort.Order.asc("transactionDate"), Sort.Order.asc("id")),
            "amount,desc", Sort.by(Sort.Order.desc("amount"), Sort.Order.desc("transactionDate"), Sort.Order.desc("id")),
            "amount,asc", Sort.by(Sort.Order.asc("amount"), Sort.Order.desc("transactionDate"), Sort.Order.desc("id"))
    );

    private final TransactionService transactionService;

    @GetMapping("/channels")
    public ResponseEntity<List<ChannelType.Presentation>> paymentChannels() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(transactionService.getPaymentChannels());
    }

    @GetMapping("/pending")
    public Page<TransactionResponse> pending(
            @RequestParam(defaultValue = "ALL") PendingReason reason,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La página no puede ser negativa y el tamaño debe estar entre 1 y 100.");
        }
        return transactionService.getPendingTransactions(reason,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "transactionDate", "id")));
    }

    @PatchMapping("/{id}/classification")
    public TransactionResponse updateClassification(
            @PathVariable Long id,
            @Valid @RequestBody TransactionClassificationRequest request
    ) {
        return transactionService.updateClassification(id, request);
    }


    // Single transaction ingestion from mobile device
    @PostMapping("/sync")
    public ResponseEntity<TransactionResponse> syncTransaction(@Valid @RequestBody TransactionSyncRequest request) {
        TransactionResponse response = transactionService.processAndSave(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    // Batch transaction ingestion (when recovering connection after offline mode)
    @PostMapping("/sync/batch")
    public ResponseEntity<List<TransactionResponse>> syncBatchTransactions(@RequestBody @NotEmpty @Size(max = 100) List<@NotNull @Valid TransactionSyncRequest> requests) {
        List<TransactionResponse> responses = transactionService.processBatch(requests);
        return new ResponseEntity<>(responses, HttpStatus.CREATED);
    }

    // Paginated list with dynamic filters for the Dashboard
    @GetMapping
    public ResponseEntity<Page<TransactionResponse>> getTransactions(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @RequestParam(required = false) FlowType flowType,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String channel,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(required = false) PendingReason pendingReason,
            @RequestParam(required = false) String merchantName,
            @RequestParam(required = false) String categoryGroup,
            @RequestParam(required = false) @Size(max = 10) String cardLast4,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "transactionDate,desc") String sort
    ) {
        if (page < 0 || size < 1 || size > 100) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST,
                "La página no puede ser negativa y el tamaño debe estar entre 1 y 100.");
        Sort resolvedSort = ALLOWED_SORTS.get(sort);
        if (resolvedSort == null) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El ordenamiento solicitado no es válido.");
        }
        Pageable pageable = PageRequest.of(page, size, resolvedSort);
        Page<TransactionResponse> result = transactionService.getTransactions(
                startDate, endDate, flowType, search, category, channel, minAmount, maxAmount,
                pendingReason, merchantName, categoryGroup, cardLast4, pageable
        );
        return ResponseEntity.ok().header("X-Fintrack-Review-Filter", pendingReason == null ? "NONE" : pendingReason.name())
                .header("X-Fintrack-Merchant-Filter", merchantName == null ? "NONE" : "APPLIED")
                .header("X-Fintrack-Category-Filter", categoryGroup == null ? "NONE" : "APPLIED")
                .header("X-Fintrack-Card-Filter", cardLast4 == null ? "NONE" : "APPLIED").body(result);
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportTransactions(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @RequestParam(required = false) FlowType flowType,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String channel,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(required = false) PendingReason pendingReason,
            @RequestParam(required = false) String merchantName,
            @RequestParam(required = false) String categoryGroup,
            @RequestParam(required = false) @Size(max = 10) String cardLast4
    ) {
        byte[] csvBytes = transactionService.exportTransactionsCsv(
                startDate, endDate, flowType, search, category, channel, minAmount, maxAmount,
                pendingReason, merchantName, categoryGroup, cardLast4
        );
        String filename = "fintrack_movimientos_" + LocalDate.now() + ".csv";
        return ResponseEntity.ok()
                .header("X-Fintrack-Review-Filter", pendingReason == null ? "NONE" : pendingReason.name())
                .header("X-Fintrack-Merchant-Filter", merchantName == null ? "NONE" : "APPLIED")
                .header("X-Fintrack-Category-Filter", categoryGroup == null ? "NONE" : "APPLIED")
                .header("X-Fintrack-Card-Filter", cardLast4 == null ? "NONE" : "APPLIED")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csvBytes);
    }
}
