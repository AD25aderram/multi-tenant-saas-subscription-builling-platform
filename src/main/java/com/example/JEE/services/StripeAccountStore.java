package com.example.JEE.services;

import com.example.JEE.dao.TenantPaymentAccountDao;
import com.example.JEE.dto.TenantPaymentAccountStatus;
import com.example.JEE.entity.TenantPaymentAccount;
import com.example.JEE.integration.stripe.StripeGateway.ConnectedAccount;
import com.example.JEE.services.exception.BusinessConflictException;
import com.example.JEE.services.exception.BusinessResourceNotFoundException;
import java.util.UUID;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StripeAccountStore {
    private final TenantPaymentAccountDao accountDao;

    public StripeAccountStore(TenantPaymentAccountDao accountDao) {
        this.accountDao = accountDao;
    }

    @Transactional(readOnly = true)
    public AccountSnapshot findForTenant(UUID tenantId) {
        TenantPaymentAccount account = accountDao.findByTenant_Id(tenantId)
                .orElseThrow(() -> new BusinessResourceNotFoundException(
                        "Tenant payment account was not found"));
        return snapshot(account);
    }

    @Transactional(readOnly = true)
    public List<UUID> findTenantIdsNeedingOnboardingSync() {
        return accountDao.findTenantIdsNeedingOnboardingSync();
    }

    @Transactional
    public AccountSnapshot attachStripeAccount(
            UUID tenantId, ConnectedAccount stripeAccount) {
        TenantPaymentAccount account = accountDao.findByTenantIdForUpdate(tenantId)
                .orElseThrow(() -> new BusinessResourceNotFoundException(
                        "Tenant payment account was not found"));
        if (account.getStripeAccountId() != null
                && !account.getStripeAccountId().equals(stripeAccount.id())) {
            throw new BusinessConflictException(
                    "Tenant is already connected to a different Stripe account");
        }
        account.setStripeAccountId(stripeAccount.id());
        applyStatus(account, stripeAccount);
        return snapshot(accountDao.save(account));
    }

    @Transactional
    public AccountSnapshot synchronizeStatus(UUID tenantId, ConnectedAccount stripeAccount) {
        TenantPaymentAccount account = accountDao.findByTenantIdForUpdate(tenantId)
                .orElseThrow(() -> new BusinessResourceNotFoundException(
                        "Tenant payment account was not found"));
        if (!stripeAccount.id().equals(account.getStripeAccountId())) {
            throw new BusinessConflictException(
                    "Stripe account does not match the tenant payment account");
        }
        applyStatus(account, stripeAccount);
        return snapshot(accountDao.save(account));
    }

    private void applyStatus(TenantPaymentAccount account, ConnectedAccount stripeAccount) {
        account.setChargesEnabled(stripeAccount.chargesEnabled());
        account.setPayoutsEnabled(stripeAccount.payoutsEnabled());
        account.setDetailsSubmitted(stripeAccount.detailsSubmitted());
        account.setRequirementsStatus(
                stripeAccount.outstandingRequirementsCount() > 0 ? "ACTION_REQUIRED" : "NONE");
        boolean ready = stripeAccount.chargesEnabled()
                && stripeAccount.payoutsEnabled()
                && stripeAccount.detailsSubmitted()
                && stripeAccount.outstandingRequirementsCount() == 0;
        account.setOnboardingStatus(ready ? "COMPLETE" : "PENDING");
    }

    private AccountSnapshot snapshot(TenantPaymentAccount account) {
        return new AccountSnapshot(
                account.getTenant().getId(),
                account.getTenant().getCountry(),
                account.getTenant().getEmail(),
                account.getStripeAccountId(),
                new TenantPaymentAccountStatus(
                        account.getStripeAccountId(),
                        account.getOnboardingStatus(),
                        account.isChargesEnabled(),
                        account.isPayoutsEnabled(),
                        account.isDetailsSubmitted(),
                        account.getRequirementsStatus()));
    }

    public record AccountSnapshot(
            UUID tenantId,
            String country,
            String email,
            String stripeAccountId,
            TenantPaymentAccountStatus status) {}
}
