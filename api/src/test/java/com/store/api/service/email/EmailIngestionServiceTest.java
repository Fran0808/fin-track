package com.store.api.service.email;

import com.store.api.model.dto.transaction.TransactionResponse;
import com.store.api.model.dto.email.EmailMessageDto;
import com.store.api.model.dto.email.EmailSyncResponse;
import com.store.api.model.dto.email.ParsedEmailTransaction;
import com.store.api.model.enums.EmailSyncFailure;
import com.store.api.model.enums.FlowType;
import com.store.api.repository.ProcessedEmailMessageRepository;
import com.store.api.service.transaction.TransactionService;
import com.store.api.service.auth.GoogleOAuthService;
import com.store.api.service.auth.GoogleOAuthService.GmailScan;
import com.store.api.service.email.client.GmailApiClient;
import com.store.api.service.email.client.ImapEmailClient;
import com.store.api.service.email.parser.BankEmailParserDispatcher;
import com.store.api.service.email.parser.BcpEmailParser;
import com.store.api.service.email.parser.YapeEmailParser;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import com.store.api.config.security.UserContext;
import com.store.api.model.entity.User;
import org.springframework.web.server.ResponseStatusException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailIngestionServiceTest {

    @Mock
    private GoogleOAuthService googleOAuthService;

    @Mock
    private GmailApiClient gmailApiClient;

    @Mock
    private ImapEmailClient imapEmailClient;

    @Mock
    private BankEmailParserDispatcher parserDispatcher;

    @Mock
    private TransactionService transactionService;

    @Mock
    private ProcessedEmailMessageRepository processedEmailRepository;

    @InjectMocks
    private EmailIngestionService emailIngestionService;

    @BeforeEach
    void setUp() {
        UserContext.setCurrentUser(User.builder().id(42L).build());
        lenient().when(googleOAuthService.getGmailScan()).thenReturn(Optional.of(new GmailScan(1L, null, null, null, null, 0)));
    }

    @AfterEach
    void clearContext() {
        UserContext.clear();
    }

    @Test
    void anonymousSyncDoesNotSelectAnotherAccountOrAccessEmail() {
        UserContext.clear();
        assertEquals(401, assertThrows(ResponseStatusException.class,
                () -> emailIngestionService.syncEmails()).getStatusCode().value());
        verifyNoInteractions(googleOAuthService, gmailApiClient, imapEmailClient,
                parserDispatcher, transactionService, processedEmailRepository);
    }

    @Test
    void skipsOverlappingSyncForTheSameUserAndReleasesTheSlotAfterFailure() throws Exception {
        when(googleOAuthService.getValidAccessToken()).thenReturn(Optional.of("synthetic-token"));
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        AtomicBoolean firstAttempt = new AtomicBoolean(true);
        doAnswer(invocation -> {
            if (UserContext.requireCurrentUser().getId() == 42L && firstAttempt.getAndSet(false)) {
                started.countDown();
                assertTrue(finish.await(5, TimeUnit.SECONDS));
                throw new EmailSyncException(EmailSyncFailure.RATE_LIMITED);
            }
            invocation.<GmailApiClient.Scan>getArgument(5).pageComplete().test(null);
            return null;
        }).when(gmailApiClient).visitFinancialEmails(anyString(), anyInt(), nullable(Long.class), any(), any(), any());

        try (var executor = Executors.newSingleThreadExecutor()) {
            var active = executor.submit(() -> {
                UserContext.setCurrentUser(User.builder().id(42L).build());
                try {
                    return assertThrows(EmailSyncException.class, emailIngestionService::syncEmails).getFailure();
                } finally {
                    UserContext.clear();
                }
            });
            try {
                assertTrue(started.await(5, TimeUnit.SECONDS));
                assertTrue(emailIngestionService.syncEmailsIfIdle().isEmpty());
                assertEquals(409, assertThrows(ResponseStatusException.class,
                        emailIngestionService::syncEmails).getStatusCode().value());
                verify(googleOAuthService, never()).recordSyncResult(anyBoolean(), any());
                verify(googleOAuthService, times(1)).getValidAccessToken();

                UserContext.setCurrentUser(User.builder().id(99L).build());
                assertEquals("SUCCESS", emailIngestionService.syncEmails().getStatus());
            } finally {
                finish.countDown();
            }
            assertEquals(EmailSyncFailure.RATE_LIMITED, active.get(5, TimeUnit.SECONDS));
        }

        UserContext.setCurrentUser(User.builder().id(42L).build());
        assertEquals("SUCCESS", emailIngestionService.syncEmails().getStatus());
        verify(googleOAuthService).recordSyncResult(false, EmailSyncFailure.RATE_LIMITED);
    }

    @Test
    void forwardsNormalizedOperationEvidenceWithoutProviderSpecificRules() {
        when(googleOAuthService.getValidAccessToken()).thenReturn(Optional.of("synthetic-token"));
        stubGmail(null, List.of(EmailMessageDto.builder().messageId("normalized-operation").body("Synthetic confirmation").build()));
        when(parserDispatcher.dispatchAndParse(any(), any(), any(), any())).thenReturn(Optional.of(
                ParsedEmailTransaction.builder().amount(new BigDecimal("81.25")).currency("PEN").flowType(FlowType.INTERNAL_TRANSFER)
                        .operationType(com.store.api.model.enums.OperationType.OWN_CARD_PAYMENT)
                        .merchantName("Reference only").channel("EXAMPLE_WALLET").operationNumber("LEGACY-IDENTITY").receiptReference("SYNTHETIC-123")
                        .transactionDate(LocalDateTime.of(2026, 1, 1, 12, 0)).transactionHash("normalized-hash").build()));
        when(transactionService.processEmailAndSave(any(), nullable(String.class))).thenReturn(TransactionResponse.builder().id(1L).build());
        assertEquals("SUCCESS", emailIngestionService.syncEmails().getStatus());
        verify(transactionService).processEmailAndSave(argThat(request ->
                request.getOperationType() == com.store.api.model.enums.OperationType.OWN_CARD_PAYMENT
                        && request.getFlowType() == FlowType.INTERNAL_TRANSFER
                        && "EXAMPLE_WALLET".equals(request.getChannel())
                        && "normalized-hash".equals(request.getTransactionHash())), eq("SYNTHETIC-123"));
    }

    @Test
    void shouldMarkTheSurveyProcessedWithoutSavingATransaction() {
        ReflectionTestUtils.setField(emailIngestionService, "parserDispatcher",
                new BankEmailParserDispatcher(List.of(new YapeEmailParser(), new BcpEmailParser())));
        when(googleOAuthService.getValidAccessToken()).thenReturn(Optional.of("test-access-token"));
        EmailMessageDto survey = EmailMessageDto.builder()
                .messageId("survey-regression")
                .from("notificaciones@notificacionesbcp.com.pe")
                .subject("Ayúdanos a saber lo que necesitas")
                .body("Te invitamos a participar de una encuesta. Participa por Gift Cards de S/ 500.")
                .sentDate(LocalDateTime.of(2026, 10, 1, 12, 39, 26))
                .internalDateMs(1790876366000L)
                .build();
        stubGmail(null, List.of(survey));

        EmailSyncResponse response = emailIngestionService.syncEmails();

        assertEquals("SUCCESS", response.getStatus());
        assertEquals(1, response.getScannedCount());
        assertEquals(0, response.getSavedCount());
        verifyNoInteractions(transactionService);
        verify(processedEmailRepository).save(argThat(message ->
                message.getMessageId().startsWith("v2:") && !message.getMessageId().contains("survey-regression")));
        verify(googleOAuthService).saveGmailScan(any(), any(), anyLong());
    }

    @Test
    void largeEmailIsParsedInFullWhileOnlyTheStoredDiagnosticCopyIsBounded() {
        String body = "x".repeat(70000);
        when(googleOAuthService.getValidAccessToken()).thenReturn(Optional.of("synthetic-token"));
        stubGmail(null, List.of(EmailMessageDto.builder().messageId("large-template").body(body).build()));
        when(parserDispatcher.dispatchAndParse(any(), any(), any(), any())).thenReturn(Optional.of(
                ParsedEmailTransaction.builder().amount(new BigDecimal("2.30")).currency("PEN").flowType(FlowType.EXPENSE)
                        .merchantName("Example").transactionDate(LocalDateTime.of(2026, 10, 1, 12, 0))
                        .transactionHash("full-body-hash").rawBody(body).build()));
        when(transactionService.processEmailAndSave(any(), nullable(String.class))).thenReturn(TransactionResponse.builder().id(1L).build());
        assertEquals("SUCCESS", emailIngestionService.syncEmails().getStatus());
        verify(parserDispatcher).dispatchAndParse(any(), any(), eq(body), any());
        verify(transactionService).processEmailAndSave(argThat(request -> request.getRawNotificationText().length() == 65536
                && "full-body-hash".equals(request.getTransactionHash()) && new BigDecimal("2.30").equals(request.getAmount())), isNull());
    }

    @Test
    void shouldPerformIncrementalSyncAndAdvanceCursor() {
        String token = "mock-access-token";
        when(googleOAuthService.getValidAccessToken()).thenReturn(Optional.of(token));
        when(googleOAuthService.getLastSyncedInternalDate()).thenReturn(Optional.of(1700000000000L));

        EmailMessageDto msg = EmailMessageDto.builder()
                .messageId("msg_test_1001")
                .subject("¡Tu pago en COMERCIO MOCK fue exitoso!")
                .from("notificaciones@yape.pe")
                .sentDate(LocalDateTime.now())
                .internalDateMs(1700000060000L)
                .body("Monto total S/ 15.00")
                .build();

        stubGmail(1700000000000L, List.of(msg));

        ParsedEmailTransaction parsedTx = ParsedEmailTransaction.builder()
                .amount(new BigDecimal("15.00"))
                .currency("PEN")
                .flowType(FlowType.EXPENSE)
                .merchantName("COMERCIO MOCK")
                .channel("YAPE")
                .transactionDate(LocalDateTime.now())
                .transactionHash("hash_mock_123456")
                .rawBody("Monto total S/ 15.00")
                .build();

        when(parserDispatcher.dispatchAndParse(any(), any(), any(), any()))
                .thenReturn(Optional.of(parsedTx));
        when(transactionService.processEmailAndSave(any(), nullable(String.class)))
                .thenReturn(TransactionResponse.builder().id(1L).amount(new BigDecimal("15.00")).build());

        EmailSyncResponse response = emailIngestionService.syncEmails();

        assertNotNull(response);
        assertEquals(1, response.getScannedCount());
        assertEquals(1, response.getSavedCount());
        assertEquals("SUCCESS", response.getStatus());

        verify(processedEmailRepository, times(1)).save(any());
        verify(googleOAuthService).saveGmailScan(any(), any(), anyLong());
        verify(googleOAuthService).recordSyncResult(true, null);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "EUR")
    void recordsAnOmissionWhenTheParserCannotConfirmSoles(String currency) {
        when(googleOAuthService.getValidAccessToken()).thenReturn(Optional.of("synthetic-token"));
        stubGmail(null, List.of(EmailMessageDto.builder().messageId("unsupported-currency").build()));
        when(parserDispatcher.dispatchAndParse(any(), any(), any(), any())).thenReturn(Optional.of(
                ParsedEmailTransaction.builder().amount(new BigDecimal("27.50")).currency(currency)
                        .flowType(FlowType.INCOME).build()));

        EmailSyncResponse response = emailIngestionService.syncEmails();

        assertEquals("SUCCESS", response.getStatus());
        assertEquals(1, response.getScannedCount());
        assertEquals(0, response.getSavedCount());
        assertEquals(1, response.getUnsupportedCurrencyCount());
        verifyNoInteractions(transactionService);
        verify(processedEmailRepository).save(argThat(message -> message.getUser().getId() == 42L));
        verify(googleOAuthService).saveGmailScan(any(), any(), anyLong());
    }

    @Test
    void shouldHandleEmptyMessagesGracefullyWhenNoNewEmails() {
        String token = "mock-access-token";
        when(googleOAuthService.getValidAccessToken()).thenReturn(Optional.of(token));
        when(googleOAuthService.getLastSyncedInternalDate()).thenReturn(Optional.of(1700000000000L));

        stubGmail(1700000000000L, List.of());

        EmailSyncResponse response = emailIngestionService.syncEmails();

        assertNotNull(response);
        assertEquals(0, response.getScannedCount());
        assertEquals(0, response.getSavedCount());
        verify(processedEmailRepository, never()).save(any());
        verify(googleOAuthService).saveGmailScan(any(), any(), anyLong());
        verify(googleOAuthService).recordSyncResult(true, null);
    }

    @Test
    void shouldReportPartialSyncWhenMessageProcessingFails() {
        String token = "mock-access-token";
        when(googleOAuthService.getValidAccessToken()).thenReturn(Optional.of(token));
        EmailMessageDto message = EmailMessageDto.builder()
                .messageId("failed_message")
                .internalDateMs(1700000060000L)
                .build();
        stubGmail(null, List.of(message));
        when(parserDispatcher.dispatchAndParse(any(), any(), any(), any()))
                .thenThrow(new IllegalArgumentException("Malformed message"));

        EmailSyncResponse response = emailIngestionService.syncEmails();

        assertEquals("PARTIAL", response.getStatus());
        verify(googleOAuthService).recordSyncResult(false, com.store.api.model.enums.EmailSyncFailure.PROCESSING);
        verify(processedEmailRepository, never()).save(any());
        verify(googleOAuthService, never()).saveGmailScan(any(), any(), anyLong());
    }

    private void stubGmail(Long cursor, List<EmailMessageDto> messages) {
        doAnswer(invocation -> {
            java.util.function.Consumer<EmailMessageDto> consumer = invocation.getArgument(4);
            messages.forEach(consumer);
            invocation.<GmailApiClient.Scan>getArgument(5).pageComplete().test(null);
            return null;
        }).when(gmailApiClient).visitFinancialEmails(anyString(), anyInt(), eq(cursor), any(), any(), any());
    }

    @Test
    void resumesAtSavedPageAndPreservesTheWindowUntilTheLastPage() {
        when(googleOAuthService.getValidAccessToken()).thenReturn(Optional.of("synthetic-token"));
        var initial = new GmailScan(1L, 1790876400000L, "page-two", 20, null, 0);
        var next = new GmailScan(1L, initial.windowEnd(), "page-three", 20, null, 0);
        when(googleOAuthService.getGmailScan()).thenReturn(Optional.of(initial), Optional.of(next));
        doAnswer(invocation -> {
            GmailApiClient.Scan scan = invocation.getArgument(5);
            assertEquals(initial.windowEnd(), scan.windowEnd());
            if ("page-two".equals(scan.pageToken())) {
                invocation.<java.util.function.Consumer<EmailMessageDto>>getArgument(4).accept(
                        EmailMessageDto.builder().messageId("synthetic-second-page").build());
                assertFalse(scan.pageComplete().test("page-three"));
            } else {
                assertEquals("page-three", scan.pageToken());
                assertFalse(scan.pageComplete().test(null));
            }
            return null;
        }).when(gmailApiClient).visitFinancialEmails(anyString(), eq(20), isNull(), any(), any(), any());
        assertEquals("CONTINUING", emailIngestionService.syncEmails().getStatus());
        verify(googleOAuthService).saveGmailScan(initial, next, null);
        verify(googleOAuthService).recordSyncProgress(initial.tokenId());
        verify(googleOAuthService, never()).recordSyncResult(anyBoolean(), any());
        assertEquals("SUCCESS", emailIngestionService.syncEmails().getStatus());
        verify(googleOAuthService).saveGmailScan(eq(next), any(), eq(initial.windowEnd()));
    }

    @Test
    void persistsAnIncreasingPauseAndSkipsAllProviderCallsDuringCooldown() {
        var scan = new GmailScan(1L, 1790876400000L, "page-two", 20, null, 1);
        when(googleOAuthService.getGmailScan()).thenReturn(Optional.of(scan),
                Optional.of(new GmailScan(1L, scan.windowEnd(), scan.pageToken(), 20, Instant.now().plusSeconds(600), 2)));
        when(googleOAuthService.getValidAccessToken()).thenReturn(Optional.of("synthetic-token"));
        doThrow(new EmailSyncException(EmailSyncFailure.RATE_LIMITED)).when(gmailApiClient)
                .visitFinancialEmails(anyString(), anyInt(), isNull(), any(), any(), any());
        assertThrows(EmailSyncException.class, emailIngestionService::syncEmails);
        verify(googleOAuthService).saveGmailScan(eq(scan), argThat(saved -> saved.rateLimitCount() == 2
                && scan.pageToken().equals(saved.pageToken())
                && saved.retryAt().isAfter(Instant.now().plusSeconds(590))), isNull());
        assertEquals("PAUSED", emailIngestionService.syncEmails().getStatus());
        verify(googleOAuthService, times(1)).getValidAccessToken();
        verify(gmailApiClient, times(1)).visitFinancialEmails(anyString(), anyInt(), isNull(), any(), any(), any());
    }

    @Test
    void disconnectedUserCannotFallBackToGlobalImap() {
        when(googleOAuthService.getValidAccessToken()).thenReturn(Optional.empty());
        assertEquals(409, assertThrows(ResponseStatusException.class, emailIngestionService::syncEmails).getStatusCode().value());
        assertEquals("ERROR", emailIngestionService.testConnection().getStatus());
        verifyNoInteractions(imapEmailClient, gmailApiClient, processedEmailRepository, transactionService);
    }

    @Test
    void failedPageDoesNotAdvanceCursor() {
        when(googleOAuthService.getValidAccessToken()).thenReturn(Optional.of("synthetic-token"));
        doThrow(new IllegalStateException("simulated page failure")).when(gmailApiClient)
                .visitFinancialEmails(anyString(), anyInt(), isNull(), any(), any(), any());
        assertThrows(IllegalStateException.class, emailIngestionService::syncEmails);
        verify(googleOAuthService, never()).saveGmailScan(any(), any(), anyLong());
        verify(googleOAuthService).recordSyncResult(false, com.store.api.model.enums.EmailSyncFailure.UNKNOWN);
    }

    @Test
    void retriesOnceOnTemporaryGmailFailureAndClearsFailedStatus() {
        when(googleOAuthService.getValidAccessToken()).thenReturn(Optional.of("synthetic-token"));
        doThrow(new EmailSyncException(com.store.api.model.enums.EmailSyncFailure.TEMPORARY))
                .doAnswer(invocation -> {
                    invocation.<GmailApiClient.Scan>getArgument(5).pageComplete().test(null);
                    return null;
                })
                .when(gmailApiClient).visitFinancialEmails(eq("synthetic-token"), anyInt(), isNull(), any(), any(), any());

        EmailSyncResponse response = emailIngestionService.syncEmails();

        assertEquals("SUCCESS", response.getStatus());
        verify(gmailApiClient, times(2)).visitFinancialEmails(eq("synthetic-token"), anyInt(), isNull(), any(), any(), any());
        verify(googleOAuthService).recordSyncResult(true, null);
        verify(googleOAuthService, never()).recordSyncResult(eq(false), any());
    }

    @Test
    void refreshesTokenAndRetriesOnceWhenGmailRejectsStaleAccessToken() {
        when(googleOAuthService.getValidAccessToken()).thenReturn(Optional.of("stale-token"));
        when(googleOAuthService.refreshAccessToken()).thenReturn(Optional.of("fresh-token"));
        doThrow(new EmailSyncException(com.store.api.model.enums.EmailSyncFailure.AUTH_REQUIRED))
                .when(gmailApiClient).visitFinancialEmails(eq("stale-token"), anyInt(), isNull(), any(), any(), any());
        doAnswer(invocation -> {
            invocation.<GmailApiClient.Scan>getArgument(5).pageComplete().test(null);
            return null;
        }).when(gmailApiClient).visitFinancialEmails(eq("fresh-token"), anyInt(), isNull(), any(), any(), any());

        EmailSyncResponse response = emailIngestionService.syncEmails();

        assertEquals("SUCCESS", response.getStatus());
        verify(googleOAuthService).refreshAccessToken();
        verify(googleOAuthService).recordSyncResult(true, null);
        verify(googleOAuthService, never()).recordSyncResult(eq(false), any());
    }

    @Test
    void messageMarkersAreNamespacedByUser() {
        when(googleOAuthService.getValidAccessToken()).thenReturn(Optional.of("synthetic-token"));
        stubGmail(null, List.of(EmailMessageDto.builder().messageId("same-provider-id").build()));
        emailIngestionService.syncEmails();
        UserContext.setCurrentUser(User.builder().id(43L).build());
        emailIngestionService.syncEmails();
        var captor = org.mockito.ArgumentCaptor.forClass(com.store.api.model.entity.ProcessedEmailMessage.class);
        verify(processedEmailRepository, times(2)).save(captor.capture());
        assertNotEquals(captor.getAllValues().get(0).getMessageId(), captor.getAllValues().get(1).getMessageId());
        assertEquals(42L, captor.getAllValues().get(0).getUser().getId());
        assertEquals(43L, captor.getAllValues().get(1).getUser().getId());
    }
}
