package com.example.JEE.services;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.JEE.dao.InvoiceDao;
import com.example.JEE.dto.PaymentAttemptResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentLinkAutomationServiceTest {
    @Mock
    private StripeAccountStore stripeAccountStore;

    @Mock
    private StripeConnectService stripeConnectService;

    @Mock
    private InvoiceDao invoiceDao;

    @Mock
    private PaymentService paymentService;

    @Mock
    private NotificationService notificationService;

    private final UUID tenantId = UUID.randomUUID();
    private final UUID invoiceId = UUID.randomUUID();
    private final UUID paymentId = UUID.randomUUID();
    private PaymentLinkAutomationService automationService;
    private InvoiceDao.PaymentLinkCandidate candidate;

    @BeforeEach
    void setUp() {
        automationService = new PaymentLinkAutomationService(
                stripeAccountStore,
                stripeConnectService,
                invoiceDao,
                paymentService,
                notificationService);
        candidate = new InvoiceDao.PaymentLinkCandidate() {
            @Override
            public UUID getTenantId() {
                return tenantId;
            }

            @Override
            public UUID getInvoiceId() {
                return invoiceId;
            }
        };
        when(stripeAccountStore.findTenantIdsNeedingOnboardingSync())
                .thenReturn(List.of());
        when(invoiceDao.findOpenInvoicesAwaitingPaymentLink())
                .thenReturn(List.of(candidate));
    }

    @Test
    void createsCheckoutAndQueuesNotificationForOpenInvoice() {
        when(paymentService.createPaymentAttemptForTenant(tenantId, invoiceId))
                .thenReturn(new PaymentAttemptResponse(
                        paymentId,
                        invoiceId,
                        1,
                        "PENDING",
                        "https://checkout.stripe.test/session",
                        Instant.now().plusSeconds(3600)));

        automationService.processOpenInvoices();

        verify(notificationService).queuePaymentLink(tenantId, paymentId);
    }

    @Test
    void defersNotificationWhenConnectedAccountIsNotReady() {
        when(paymentService.createPaymentAttemptForTenant(tenantId, invoiceId))
                .thenThrow(new StripeAccountNotReadyException(
                        "Complete Stripe Connect onboarding before collecting payments"));

        automationService.processOpenInvoices();

        verify(notificationService, never()).queuePaymentLink(tenantId, paymentId);
    }
}
