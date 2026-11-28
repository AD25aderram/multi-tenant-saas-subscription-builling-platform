package com.example.JEE.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.JEE.dto.TenantPaymentAccountStatus;
import com.example.JEE.integration.stripe.StripeGateway;
import com.example.JEE.integration.stripe.StripeProperties;
import com.example.JEE.services.exception.BusinessRuleViolationException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StripeConnectServiceTest {
    @Mock
    private StripeGateway stripeGateway;

    @Mock
    private StripeAccountStore accountStore;

    @Mock
    private CurrentTenantProvider currentTenantProvider;

    private final UUID tenantId = UUID.randomUUID();
    private StripeConnectService stripeConnectService;

    @BeforeEach
    void setUp() {
        StripeProperties properties = new StripeProperties(
                "sk_test_x",
                "https://api.stripe.com",
                "https://example.com/connect/return",
                "https://example.com/connect/refresh",
                "https://example.com/payment/success",
                "https://example.com/payment/cancel",
                "2026-11-18.endive");
        stripeConnectService = new StripeConnectService(
                stripeGateway, accountStore, currentTenantProvider, properties);
    }

    @Test
    void createsAccountRetrySafelyAndReturnsOnboardingUrl() {
        when(currentTenantProvider.requireCurrentTenantId()).thenReturn(tenantId);
        StripeAccountStore.AccountSnapshot unconnected =
                new StripeAccountStore.AccountSnapshot(
                        tenantId, "US", "merchant@example.com", null, null);
        StripeGateway.ConnectedAccount stripeAccount =
                new StripeGateway.ConnectedAccount("acct_123", false, false, false, 2);
        StripeAccountStore.AccountSnapshot connected =
                new StripeAccountStore.AccountSnapshot(
                        tenantId,
                        "US",
                        "merchant@example.com",
                        "acct_123",
                        new TenantPaymentAccountStatus(
                                "acct_123", "PENDING", false, false, false, "ACTION_REQUIRED"));
        when(accountStore.findForTenant(tenantId)).thenReturn(unconnected);
        when(stripeGateway.createConnectedAccount(
                "US", "merchant@example.com", "connect-account-v2-" + tenantId))
                .thenReturn(stripeAccount);
        when(accountStore.attachStripeAccount(tenantId, stripeAccount)).thenReturn(connected);
        when(stripeGateway.createOnboardingLink(
                eq("acct_123"),
                eq("https://example.com/connect/refresh"),
                eq("https://example.com/connect/return"),
                any()))
                .thenReturn(new StripeGateway.OnboardingLink("https://connect.stripe.test/link"));

        String link = stripeConnectService.createOnboardingLink();

        assertEquals("https://connect.stripe.test/link", link);
        verify(accountStore).attachStripeAccount(tenantId, stripeAccount);
    }

    @Test
    void refreshesStripeStatusAndPersistsAccountReadiness() {
        when(currentTenantProvider.requireCurrentTenantId()).thenReturn(tenantId);
        StripeAccountStore.AccountSnapshot connected =
                new StripeAccountStore.AccountSnapshot(
                        tenantId, "US", "merchant@example.com", "acct_123", null);
        StripeGateway.ConnectedAccount readyAccount =
                new StripeGateway.ConnectedAccount("acct_123", true, true, true, 0);
        TenantPaymentAccountStatus readyStatus = new TenantPaymentAccountStatus(
                "acct_123", "COMPLETE", true, true, true, "NONE");
        when(accountStore.findForTenant(tenantId)).thenReturn(connected);
        when(stripeGateway.retrieveConnectedAccount("acct_123")).thenReturn(readyAccount);
        when(accountStore.synchronizeStatus(tenantId, readyAccount))
                .thenReturn(new StripeAccountStore.AccountSnapshot(
                        tenantId, "US", "merchant@example.com", "acct_123", readyStatus));

        TenantPaymentAccountStatus result =
                stripeConnectService.synchronizeAccountStatus();

        assertEquals("COMPLETE", result.onboardingStatus());
        assertTrue(result.chargesEnabled());
        verify(accountStore).synchronizeStatus(tenantId, readyAccount);
    }

    @Test
    void blocksPaymentsUntilAccountIsReady() {
        when(currentTenantProvider.requireCurrentTenantId()).thenReturn(tenantId);
        TenantPaymentAccountStatus pendingStatus = new TenantPaymentAccountStatus(
                "acct_123", "PENDING", false, false, false, "ACTION_REQUIRED");
        StripeGateway.ConnectedAccount stripeAccount =
                new StripeGateway.ConnectedAccount("acct_123", false, false, false, 2);
        when(accountStore.findForTenant(tenantId)).thenReturn(
                new StripeAccountStore.AccountSnapshot(
                        tenantId, "US", "merchant@example.com", "acct_123", null));
        when(stripeGateway.retrieveConnectedAccount("acct_123")).thenReturn(stripeAccount);
        when(accountStore.synchronizeStatus(tenantId, stripeAccount))
                .thenReturn(new StripeAccountStore.AccountSnapshot(
                        tenantId, "US", "merchant@example.com", "acct_123", pendingStatus));

        assertThrows(
                BusinessRuleViolationException.class,
                () -> stripeConnectService.requireReadyAccountForPayments());
    }
}
