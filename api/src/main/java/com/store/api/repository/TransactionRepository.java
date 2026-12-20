package com.store.api.repository;

import com.store.api.model.entity.Transaction;
import com.store.api.model.entity.User;
import com.store.api.model.enums.FlowType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long>, JpaSpecificationExecutor<Transaction>, TransactionSummaryRepository {

    @Query(value = "SELECT CAST(pg_advisory_xact_lock(hashtextextended(CAST(:userId AS text) || ':' || :hash, 0)) AS text)", nativeQuery = true)
    String lockTransactionHash(@Param("userId") Long userId, @Param("hash") String hash);

    boolean existsByTransactionHashAndUser(String transactionHash, User user);

    Optional<Transaction> findByTransactionHashAndUser(String transactionHash, User user);
    Optional<Transaction> findByIdAndUser(Long id, User user);
    @Query("SELECT DISTINCT upper(t.channel) FROM Transaction t WHERE t.user.id = :userId ORDER BY upper(t.channel)")
    List<String> findPaymentChannels(@Param("userId") Long userId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Transaction t WHERE t.id = :id AND t.user = :user")
    Optional<Transaction> findLockedByIdAndUser(@Param("id") Long id, @Param("user") User user);
    Optional<Transaction> findByReconciledToIdAndUser(Long reconciledToId, User user);

    @Query("SELECT t FROM Transaction t WHERE t.user = :user AND t.captureOrigin IN (com.store.api.model.enums.CaptureOrigin.EMAIL, com.store.api.model.enums.CaptureOrigin.PHONE) AND t.reconciledToId IS NULL AND t.amount = :amount AND t.flowType = :flow AND t.transactionDate >= :start AND t.transactionDate < :end AND NOT EXISTS (SELECT m.id FROM Transaction m WHERE m.user = :user AND m.reconciledToId = t.id)")
    List<Transaction> findManualReconciliationCandidates(@Param("user") User user, @Param("amount") BigDecimal amount,
            @Param("flow") FlowType flow, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
            org.springframework.data.domain.Pageable pageable);


    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Transaction t WHERE t.user = :user AND t.id IN :ids ORDER BY t.id")
    List<Transaction> lockHistorySelection(@Param("user") User user, @Param("ids") List<Long> ids);

    @Query("SELECT COALESCE(SUM(t.amount), 0) FROM Transaction t WHERE t.reconciledToId IS NULL AND t.flowType = :flowType AND t.user.id = :userId")
    BigDecimal sumAmountByFlowType(@Param("flowType") FlowType flowType, @Param("userId") Long userId);

    @Query("SELECT COALESCE(SUM(t.amount), 0) FROM Transaction t WHERE t.reconciledToId IS NULL AND t.flowType = :flowType AND t.transactionDate >= :start AND t.transactionDate <= :end AND t.user.id = :userId")
    BigDecimal sumAmountByFlowTypeAndDateRange(
            @Param("flowType") FlowType flowType,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            @Param("userId") Long userId
    );

    @Query("SELECT t FROM Transaction t WHERE t.reconciledToId IS NULL AND t.flowType = 'EXPENSE' AND t.user.id = :userId ORDER BY t.transactionDate DESC LIMIT 1")
    Optional<Transaction> findLatestExpense(@Param("userId") Long userId);

    @Query("SELECT t FROM Transaction t WHERE t.reconciledToId IS NULL AND t.flowType = 'EXPENSE' AND t.user.id = :userId AND t.transactionDate >= :start AND t.transactionDate <= :end ORDER BY t.amount DESC, t.transactionDate ASC, t.id ASC LIMIT 1")
    Optional<Transaction> findLargestExpense(@Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end, @Param("userId") Long userId);

    @Query("""
            SELECT UPPER(TRIM(t.channel)), NULLIF(TRIM(t.cardLast4), ''), COALESCE(SUM(t.amount), 0), COUNT(t)
            FROM Transaction t
            WHERE t.reconciledToId IS NULL AND t.flowType = 'EXPENSE'
                AND t.transactionDate >= :start AND t.transactionDate <= :end AND t.user.id = :userId
            GROUP BY UPPER(TRIM(t.channel)), NULLIF(TRIM(t.cardLast4), '')
            ORDER BY SUM(t.amount) DESC
            """)
    List<Object[]> findExpenseBreakdownByChannel(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            @Param("userId") Long userId
    );

    @Query("SELECT NULLIF(TRIM(t.category), ''), SUM(t.amount), COUNT(t) FROM Transaction t WHERE t.reconciledToId IS NULL AND t.flowType = 'EXPENSE' AND t.transactionDate >= :start AND t.transactionDate <= :end AND t.user.id = :userId GROUP BY NULLIF(TRIM(t.category), '') ORDER BY SUM(t.amount) DESC, NULLIF(TRIM(t.category), '') ASC NULLS LAST")
    List<Object[]> findExpenseBreakdownByCategory(@Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end, @Param("userId") Long userId);

    String PERIOD_EXPENSES_BY_MERCHANT = """
            SELECT t.contactName, COALESCE(SUM(t.amount), 0), COUNT(t)
            FROM Transaction t
            WHERE t.reconciledToId IS NULL AND t.flowType = 'EXPENSE'
                AND t.transactionDate >= :start AND t.transactionDate <= :end AND t.user.id = :userId
            GROUP BY t.contactName
            """;

    @Query(PERIOD_EXPENSES_BY_MERCHANT + " ORDER BY SUM(t.amount) DESC, COUNT(t) DESC, t.contactName ASC LIMIT 5")
    List<Object[]> findTopMerchants(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            @Param("userId") Long userId
    );

    @Query(PERIOD_EXPENSES_BY_MERCHANT + " ORDER BY COUNT(t) DESC, SUM(t.amount) DESC, t.contactName ASC LIMIT 5")
    List<Object[]> findMostFrequentMerchants(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            @Param("userId") Long userId
    );

    @Query("SELECT t.transactionDate, t.amount FROM Transaction t WHERE t.reconciledToId IS NULL AND t.flowType = 'EXPENSE' AND t.transactionDate >= :start AND t.transactionDate <= :end AND t.user.id = :userId ORDER BY t.transactionDate")
    List<Object[]> findExpenseAmountsByDateRange(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            @Param("userId") Long userId
    );

    @Query("SELECT COUNT(t) FROM Transaction t WHERE t.reconciledToId IS NULL AND t.user.id = :userId")
    long countByUserId(@Param("userId") Long userId);
}
