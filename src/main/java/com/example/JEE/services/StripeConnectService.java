package com.example.JEE.services;

import com.example.JEE.dto.TenantPaymentAccountStatus;
import com.example.JEE.integration.stripe.StripeGateway;
import com.example.JEE.integration.stripe.StripeGateway.ConnectedAccount;
import com.example.JEE.integration.stripe.StripeIntegrationException;
import com.example.JEE.integration.stripe.StripeProperties;
import com.example.JEE.services.exception.BusinessRuleViolationException;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class StripeConnectService {
    private final StripeGateway stripeGateway;
    private final StripeAccountStore accountStore;
    private final CurrentTenantProvider currentTenantProvider;
    private final StripeProperties properties;

    public StripeConnectService(
            StripeGateway stripeGateway,
            StripeAccountStore accountStore,
            CurrentTenantProvider currentTenantProvider,
            StripeProperties properties) {
        this.stripeGateway = stripeGateway;
        this.accountStore = accountStore;
        this.currentTenantProvider = currentTenantProvider;
        this.properties = properties;
    }

    public String createOnboardingLink() {
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        requireConfiguredUrl(properties.onboardingRefreshUrl(), "onboarding refresh URL");
        requireConfiguredUrl(properties.onboardingReturnUrl(), "onboarding return URL");
        StripeAccountStore.AccountSnapshot account = accountStore.findForTenant(tenantId);
        if (account.stripeAccountId() == null) {
            ConnectedAccount created = stripeGateway.createConnectedAccount(
                    account.country(),
                    account.email(),
                    "connect-account-v2-" + tenantId);
            account = accountStore.attachStripeAccount(tenantId, created);
        }
        return stripeGateway.createOnboardingLink(
                        account.stripeAccountId(),
                        properties.onboardingRefreshUrl(),
                        properties.onboardingReturnUrl(),
                        "onboarding-link-" + UUID.randomUUID())
                .url();
    }

    public TenantPaymentAccountStatus getAccountStatus() {
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        return accountStore.findForTenant(tenantId).status();
    }

    public TenantPaymentAccountStatus synchronizeAccountStatus() {
        return synchronizeAccountStatus(currentTenantProvider.requireCurrentTenantId());
    }

    TenantPaymentAccountStatus synchronizeAccountStatus(UUID tenantId) {
        StripeAccountStore.AccountSnapshot account = accountStore.findForTenant(tenantId);
        if (account.stripeAccountId() == null) {
            throw new BusinessRuleViolationException(
                    "Start Stripe onboarding before synchronizing account status");
        }
        ConnectedAccount latest = stripeGateway.retrieveConnectedAccount(
                account.stripeAccountId());
        return accountStore.synchronizeStatus(tenantId, latest).status();
    }

    String requireReadyAccountForPayments() {
        return requireReadyAccountForPayments(
                currentTenantProvider.requireCurrentTenantId());
    }

    String requireReadyAccountForPayments(UUID tenantId) {
        TenantPaymentAccountStatus status = synchronizeAccountStatus(tenantId);
        if (!"COMPLETE".equals(status.onboardingStatus())
                || !status.chargesEnabled()) {
            throw new StripeAccountNotReadyException(
                    "Complete Stripe Connect onboarding before collecting payments");
        }
        return status.stripeAccountId();
    }

    private void requireConfiguredUrl(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new StripeIntegrationException("Stripe " + name + " is not configured");
        }
    }
}
