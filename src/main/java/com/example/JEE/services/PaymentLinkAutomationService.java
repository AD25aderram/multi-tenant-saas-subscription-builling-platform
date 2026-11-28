package com.example.JEE.services;

import com.example.JEE.dao.InvoiceDao;
import com.example.JEE.dto.PaymentAttemptResponse;
import com.example.JEE.integration.stripe.StripeIntegrationException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class PaymentLinkAutomationService {
    private static final Logger logger =
            LoggerFactory.getLogger(PaymentLinkAutomationService.class);

    private final StripeAccountStore stripeAccountStore;
    private final StripeConnectService stripeConnectService;
    private final InvoiceDao invoiceDao;
    private final PaymentService paymentService;
    private final NotificationService notificationService;

    public PaymentLinkAutomationService(
            StripeAccountStore stripeAccountStore,
            StripeConnectService stripeConnectService,
            InvoiceDao invoiceDao,
            PaymentService paymentService,
            NotificationService notificationService) {
        this.stripeAccountStore = stripeAccountStore;
        this.stripeConnectService = stripeConnectService;
        this.invoiceDao = invoiceDao;
        this.paymentService = paymentService;
        this.notificationService = notificationService;
    }

    public void processOpenInvoices() {
        synchronizeIncompleteAccounts();
        for (InvoiceDao.PaymentLinkCandidate candidate
                : invoiceDao.findOpenInvoicesAwaitingPaymentLink()) {
            processInvoice(candidate);
        }
    }

    private void synchronizeIncompleteAccounts() {
        for (UUID tenantId : stripeAccountStore.findTenantIdsNeedingOnboardingSync()) {
            try {
                stripeConnectService.synchronizeAccountStatus(tenantId);
            } catch (StripeIntegrationException exception) {
                logger.error(
                        "Could not synchronize Stripe account for tenant {}",
                        tenantId,
                        exception);
            }
        }
    }

    private void processInvoice(InvoiceDao.PaymentLinkCandidate candidate) {
        try {
            PaymentAttemptResponse attempt = paymentService.createPaymentAttemptForTenant(
                    candidate.getTenantId(), candidate.getInvoiceId());
            notificationService.queuePaymentLink(
                    candidate.getTenantId(), attempt.paymentId());
        } catch (StripeAccountNotReadyException exception) {
            logger.info(
                    "Deferring payment link for invoice {} until Stripe Connect is ready",
                    candidate.getInvoiceId());
        } catch (StripeIntegrationException exception) {
            logger.error(
                    "Could not create Stripe Checkout for invoice {}",
                    candidate.getInvoiceId(),
                    exception);
        }
    }
}
