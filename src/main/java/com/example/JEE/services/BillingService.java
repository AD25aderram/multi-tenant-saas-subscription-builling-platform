package com.example.JEE.services;

import com.example.JEE.dao.CustomerSubscriptionDao;
import com.example.JEE.dao.InvoiceDao;
import com.example.JEE.dao.InvoiceLineItemDao;
import com.example.JEE.dto.InvoiceResponse;
import com.example.JEE.entity.CustomerSubscription;
import com.example.JEE.entity.Invoice;
import com.example.JEE.entity.InvoiceLineItem;
import com.example.JEE.entity.PlanPrice;
import com.example.JEE.services.exception.BusinessResourceNotFoundException;
import com.example.JEE.services.exception.BusinessRuleViolationException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BillingService {
    private static final long INVOICE_PAYMENT_TERM_DAYS = 7;
    private static final Set<String> VOIDABLE_STATUSES = Set.of("DRAFT", "OPEN", "OVERDUE");

    private final CustomerSubscriptionDao subscriptionDao;
    private final InvoiceDao invoiceDao;
    private final InvoiceLineItemDao invoiceLineItemDao;
    private final CurrentTenantProvider currentTenantProvider;
    private final AuditService auditService;

    public BillingService(
            CustomerSubscriptionDao subscriptionDao,
            InvoiceDao invoiceDao,
            InvoiceLineItemDao invoiceLineItemDao,
            CurrentTenantProvider currentTenantProvider,
            AuditService auditService) {
        this.subscriptionDao = subscriptionDao;
        this.invoiceDao = invoiceDao;
        this.invoiceLineItemDao = invoiceLineItemDao;
        this.currentTenantProvider = currentTenantProvider;
        this.auditService = auditService;
    }

    @Transactional
    public Invoice createInitialInvoice(CustomerSubscription subscription) {
        if (subscription == null || subscription.getPlanPrice() == null) {
            throw new BusinessRuleViolationException(
                    "A saved subscription with a plan price is required");
        }
        return createInvoiceIfAbsent(
                subscription,
                subscription.getCurrentPeriodStart(),
                subscription.getCurrentPeriodEnd(),
                subscription.getPlanPrice(),
                Instant.now());
    }

    @Transactional(readOnly = true)
    public List<InvoiceResponse> listInvoices() {
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        return invoiceDao.findAllByTenant_IdOrderByCreatedAtDesc(tenantId).stream()
                .map(invoice -> new InvoiceResponse(
                        invoice.getId(),
                        invoice.getInvoiceNumber(),
                        invoice.getCustomer().getFirstName() + " "
                                + invoice.getCustomer().getLastName(),
                        invoice.getCreatedAt(),
                        invoice.getDueDate(),
                        invoice.getTotalMinor(),
                        invoice.getCurrency().trim(),
                        invoice.getStatus(),
                        invoice.getPeriodStart(),
                        invoice.getPeriodEnd()))
                .toList();
    }

    @Transactional
    public void processHourlyBilling(Instant now) {
        if (now == null) {
            throw new BusinessRuleViolationException("A billing time is required");
        }

        for (CustomerSubscription subscription : subscriptionDao.findDueForBilling(now)) {
            processRenewal(subscription, now);
        }
        markOverdueInvoices(now);
    }

    @Transactional
    public Invoice voidInvoice(UUID invoiceId) {
        if (invoiceId == null) {
            throw new BusinessRuleViolationException("An invoice is required");
        }
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        Invoice invoice = invoiceDao.findByTenantIdAndInvoiceIdForUpdate(tenantId, invoiceId)
                .orElseThrow(() -> new BusinessResourceNotFoundException("Invoice was not found"));
        if ("VOID".equals(invoice.getStatus())) {
            return invoice;
        }
        if (!VOIDABLE_STATUSES.contains(invoice.getStatus())) {
            throw new BusinessRuleViolationException(
                    "Only unpaid invoices can be voided");
        }
        invoice.setStatus("VOID");
        Invoice savedInvoice = invoiceDao.save(invoice);
        auditService.recordUserAction("INVOICE_VOIDED", "Invoice", savedInvoice.getId());
        return savedInvoice;
    }

    private void processRenewal(CustomerSubscription subscription, Instant now) {
        if (subscription.isCancelAtPeriodEnd()) {
            subscription.setStatus("CANCELED");
            subscription.setScheduledPlanPrice(null);
            return;
        }

        Instant periodStart = subscription.getNextBillingDate();
        Instant periodEnd = BillingPeriodCalculator.nextPeriodEnd(
                periodStart,
                subscription.getBillingInterval(),
                subscription.getIntervalCount(),
                subscription.getBillingAnchorDay());
        PlanPrice price = subscription.getScheduledPlanPrice() == null
                ? subscription.getPlanPrice()
                : subscription.getScheduledPlanPrice();
        createInvoiceIfAbsent(subscription, periodStart, periodEnd, price, now);

        subscription.setPlanPrice(price);
        subscription.setScheduledPlanPrice(null);
        subscription.setCurrentPeriodStart(periodStart);
        subscription.setCurrentPeriodEnd(periodEnd);
        subscription.setNextBillingDate(periodEnd);
        subscriptionDao.save(subscription);
    }

    private Invoice createInvoiceIfAbsent(
            CustomerSubscription subscription,
            Instant periodStart,
            Instant periodEnd,
            PlanPrice price,
            Instant createdAt) {
        return invoiceDao.findBySubscription_IdAndPeriodStartAndPeriodEnd(
                        subscription.getId(), periodStart, periodEnd)
                .orElseGet(() -> saveInvoice(
                        subscription, periodStart, periodEnd, price, createdAt));
    }

    private Invoice saveInvoice(
            CustomerSubscription subscription,
            Instant periodStart,
            Instant periodEnd,
            PlanPrice price,
            Instant createdAt) {
        Invoice invoice = new Invoice();
        invoice.setTenant(subscription.getTenant());
        invoice.setCustomer(subscription.getCustomer());
        invoice.setSubscription(subscription);
        invoice.setInvoiceNumber("INV-" + UUID.randomUUID());
        invoice.setStatus("OPEN");
        invoice.setPeriodStart(periodStart);
        invoice.setPeriodEnd(periodEnd);
        invoice.setSubtotalMinor(price.getAmountMinor());
        invoice.setTaxMinor(0);
        invoice.setTotalMinor(price.getAmountMinor());
        invoice.setCurrency(price.getCurrency().trim());
        invoice.setDueDate(createdAt.plus(INVOICE_PAYMENT_TERM_DAYS, ChronoUnit.DAYS));
        Invoice savedInvoice = invoiceDao.save(invoice);

        InvoiceLineItem lineItem = new InvoiceLineItem();
        lineItem.setTenant(subscription.getTenant());
        lineItem.setInvoice(savedInvoice);
        lineItem.setDescription(subscription.getPlan().getName()
                + " subscription (" + periodStart + " to " + periodEnd + ")");
        lineItem.setQuantity(1);
        lineItem.setUnitAmountMinor(price.getAmountMinor());
        lineItem.setAmountMinor(price.getAmountMinor());
        invoiceLineItemDao.save(lineItem);
        return savedInvoice;
    }

    private void markOverdueInvoices(Instant now) {
        for (Invoice invoice : invoiceDao.findDueForStatusForUpdate("OPEN", now)) {
            invoice.setStatus("OVERDUE");
            CustomerSubscription subscription = subscriptionDao
                    .findByTenantIdAndSubscriptionIdForUpdate(
                            invoice.getTenant().getId(), invoice.getSubscription().getId())
                    .orElseThrow(() -> new BusinessResourceNotFoundException(
                            "Invoice subscription was not found"));
            if ("ACTIVE".equals(subscription.getStatus())) {
                subscription.setStatus("PAST_DUE");
            }
        }
    }
}
