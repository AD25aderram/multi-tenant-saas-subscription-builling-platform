package com.example.JEE.services;

import com.example.JEE.dao.CustomerDao;
import com.example.JEE.dao.CustomerSubscriptionDao;
import com.example.JEE.dao.PlanDao;
import com.example.JEE.dao.PlanPriceDao;
import com.example.JEE.dto.CancelAtPeriodEndRequest;
import com.example.JEE.dto.ChangeSubscriptionPriceRequest;
import com.example.JEE.dto.CreateSubscriptionRequest;
import com.example.JEE.dto.PlanPriceResponse;
import com.example.JEE.dto.SubscriptionResponse;
import com.example.JEE.entity.Customer;
import com.example.JEE.entity.CustomerSubscription;
import com.example.JEE.entity.Plan;
import com.example.JEE.entity.PlanPrice;
import com.example.JEE.services.exception.BusinessResourceNotFoundException;
import com.example.JEE.services.exception.BusinessRuleViolationException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SubscriptionService {
    private static final Set<String> CANCELABLE_STATUSES = Set.of("ACTIVE", "PAST_DUE");

    private final CustomerSubscriptionDao subscriptionDao;
    private final CustomerDao customerDao;
    private final PlanDao planDao;
    private final PlanPriceDao planPriceDao;
    private final BillingService billingService;
    private final CurrentTenantProvider currentTenantProvider;
    private final AuditService auditService;

    public SubscriptionService(
            CustomerSubscriptionDao subscriptionDao,
            CustomerDao customerDao,
            PlanDao planDao,
            PlanPriceDao planPriceDao,
            BillingService billingService,
            CurrentTenantProvider currentTenantProvider,
            AuditService auditService) {
        this.subscriptionDao = subscriptionDao;
        this.customerDao = customerDao;
        this.planDao = planDao;
        this.planPriceDao = planPriceDao;
        this.billingService = billingService;
        this.currentTenantProvider = currentTenantProvider;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<SubscriptionResponse> listSubscriptions() {
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        return subscriptionDao.findAllByTenant_IdOrderByCreatedAtDesc(tenantId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public SubscriptionResponse getSubscription(UUID subscriptionId) {
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        return toResponse(findSubscription(tenantId, subscriptionId));
    }

    @Transactional
    public SubscriptionResponse subscribe(CreateSubscriptionRequest request) {
        validateCreateRequest(request);
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        Plan plan = planDao.findByTenantIdAndPlanIdForUpdate(tenantId, request.planId())
                .orElseThrow(() -> new BusinessResourceNotFoundException("Plan was not found"));
        if (!plan.isActive()) {
            throw new BusinessRuleViolationException("Cannot subscribe to an inactive plan");
        }
        Customer customer = customerDao.findByTenantIdAndCustomerIdForUpdate(
                        tenantId, request.customerId())
                .orElseThrow(() -> new BusinessResourceNotFoundException("Customer was not found"));
        if (!"ACTIVE".equals(customer.getStatus())) {
            throw new BusinessRuleViolationException("Cannot subscribe an archived customer");
        }

        Instant start = Instant.now();
        PlanPrice price = requirePriceForPlan(tenantId, plan.getId(), request.planPriceId());
        requireEffectivePrice(tenantId, plan.getId(), price, start);
        int anchorDay = start.atZone(ZoneOffset.UTC).getDayOfMonth();
        Instant periodEnd = BillingPeriodCalculator.nextPeriodEnd(
                start, plan.getBillingInterval(), plan.getIntervalCount(), anchorDay);

        CustomerSubscription subscription = new CustomerSubscription();
        subscription.setTenant(plan.getTenant());
        subscription.setCustomer(customer);
        subscription.setPlan(plan);
        subscription.setPlanPrice(price);
        subscription.setStatus("PENDING");
        subscription.setBillingInterval(plan.getBillingInterval());
        subscription.setIntervalCount(plan.getIntervalCount());
        subscription.setBillingAnchorDay(anchorDay);
        subscription.setStartDate(start);
        subscription.setCurrentPeriodStart(start);
        subscription.setCurrentPeriodEnd(periodEnd);
        subscription.setNextBillingDate(periodEnd);
        CustomerSubscription savedSubscription = subscriptionDao.save(subscription);
        billingService.createInitialInvoice(savedSubscription);
        auditService.recordUserAction(
                "SUBSCRIPTION_CREATED", "CustomerSubscription", savedSubscription.getId());
        return toResponse(savedSubscription);
    }

    @Transactional
    public SubscriptionResponse schedulePriceChange(
            UUID subscriptionId,
            ChangeSubscriptionPriceRequest request) {
        if (request == null || request.planPriceId() == null) {
            throw new BusinessRuleViolationException("A new plan price is required");
        }
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        CustomerSubscription subscription = findSubscriptionForUpdate(tenantId, subscriptionId);
        requireStatus(subscription, "ACTIVE", "Price changes can only be scheduled for active subscriptions");
        if (subscription.isCancelAtPeriodEnd()) {
            throw new BusinessRuleViolationException(
                    "Cannot schedule a price change for a subscription set to cancel");
        }

        Plan plan = planDao.findByTenantIdAndPlanIdForUpdate(tenantId, subscription.getPlan().getId())
                .orElseThrow(() -> new BusinessResourceNotFoundException("Plan was not found"));
        if (!plan.isActive()) {
            throw new BusinessRuleViolationException(
                    "Cannot schedule a price change for an inactive plan");
        }
        PlanPrice price = requirePriceForPlan(tenantId, plan.getId(), request.planPriceId());
        requireEffectivePrice(tenantId, plan.getId(), price, subscription.getCurrentPeriodEnd());
        subscription.setScheduledPlanPrice(price);
        CustomerSubscription savedSubscription = subscriptionDao.save(subscription);
        auditService.recordUserAction(
                "SUBSCRIPTION_PRICE_CHANGE_SCHEDULED",
                "CustomerSubscription",
                savedSubscription.getId());
        return toResponse(savedSubscription);
    }

    @Transactional
    public SubscriptionResponse setCancelAtPeriodEnd(
            UUID subscriptionId,
            CancelAtPeriodEndRequest request) {
        if (request == null) {
            throw new BusinessRuleViolationException("Cancellation settings are required");
        }
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        CustomerSubscription subscription = findSubscriptionForUpdate(tenantId, subscriptionId);
        requireCancelable(subscription);
        subscription.setCancelAtPeriodEnd(request.enabled());
        CustomerSubscription savedSubscription = subscriptionDao.save(subscription);
        auditService.recordUserAction(
                "SUBSCRIPTION_CANCEL_AT_PERIOD_END_CHANGED",
                "CustomerSubscription",
                savedSubscription.getId());
        return toResponse(savedSubscription);
    }

    @Transactional
    public SubscriptionResponse cancelImmediately(UUID subscriptionId) {
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        CustomerSubscription subscription = findSubscriptionForUpdate(tenantId, subscriptionId);
        requireCancelable(subscription);
        subscription.setStatus("CANCELED");
        subscription.setCancelAtPeriodEnd(false);
        subscription.setScheduledPlanPrice(null);
        CustomerSubscription savedSubscription = subscriptionDao.save(subscription);
        auditService.recordUserAction(
                "SUBSCRIPTION_CANCELED", "CustomerSubscription", savedSubscription.getId());
        return toResponse(savedSubscription);
    }

    @Transactional
    public SubscriptionResponse confirmPayment(UUID subscriptionId) {
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        CustomerSubscription subscription = findSubscriptionForUpdate(tenantId, subscriptionId);
        if ("CANCELED".equals(subscription.getStatus())) {
            throw invalidTransition(subscription, "ACTIVE");
        }
        if ("PENDING".equals(subscription.getStatus()) || "PAST_DUE".equals(subscription.getStatus())) {
            subscription.setStatus("ACTIVE");
            return toResponse(subscriptionDao.save(subscription));
        }
        if ("ACTIVE".equals(subscription.getStatus())) {
            return toResponse(subscription);
        }
        throw invalidTransition(subscription, "ACTIVE");
    }

    @Transactional
    public SubscriptionResponse markInvoiceOverdue(UUID subscriptionId) {
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        CustomerSubscription subscription = findSubscriptionForUpdate(tenantId, subscriptionId);
        if ("PAST_DUE".equals(subscription.getStatus())) {
            return toResponse(subscription);
        }
        requireStatus(subscription, "ACTIVE", "Only active subscriptions can become past due");
        subscription.setStatus("PAST_DUE");
        return toResponse(subscriptionDao.save(subscription));
    }

    @Transactional
    public SubscriptionResponse advancePeriod(UUID subscriptionId, Instant at) {
        if (at == null) {
            throw new BusinessRuleViolationException("A period-end time is required");
        }
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        CustomerSubscription subscription = findSubscriptionForUpdate(tenantId, subscriptionId);
        if (subscription.getCurrentPeriodEnd().isAfter(at)) {
            throw new BusinessRuleViolationException("The current billing period has not ended");
        }
        requireCancelable(subscription);
        if (subscription.isCancelAtPeriodEnd()) {
            subscription.setStatus("CANCELED");
            subscription.setScheduledPlanPrice(null);
            return toResponse(subscriptionDao.save(subscription));
        }
        requireStatus(subscription, "ACTIVE", "Past-due subscriptions cannot renew");

        Instant nextStart = subscription.getCurrentPeriodEnd();
        if (subscription.getScheduledPlanPrice() != null) {
            subscription.setPlanPrice(subscription.getScheduledPlanPrice());
            subscription.setScheduledPlanPrice(null);
        }
        Instant nextEnd = BillingPeriodCalculator.nextPeriodEnd(
                nextStart,
                subscription.getBillingInterval(),
                subscription.getIntervalCount(),
                subscription.getBillingAnchorDay());
        subscription.setCurrentPeriodStart(nextStart);
        subscription.setCurrentPeriodEnd(nextEnd);
        subscription.setNextBillingDate(nextEnd);
        return toResponse(subscriptionDao.save(subscription));
    }

    private CustomerSubscription findSubscription(UUID tenantId, UUID subscriptionId) {
        return subscriptionDao.findByTenant_IdAndId(tenantId, subscriptionId)
                .orElseThrow(() ->
                        new BusinessResourceNotFoundException("Subscription was not found"));
    }

    private CustomerSubscription findSubscriptionForUpdate(UUID tenantId, UUID subscriptionId) {
        return subscriptionDao.findByTenantIdAndSubscriptionIdForUpdate(tenantId, subscriptionId)
                .orElseThrow(() ->
                        new BusinessResourceNotFoundException("Subscription was not found"));
    }

    private PlanPrice requirePriceForPlan(UUID tenantId, UUID planId, UUID priceId) {
        return planPriceDao.findByTenant_IdAndId(tenantId, priceId)
                .filter(price -> price.getPlan().getId().equals(planId))
                .orElseThrow(() -> new BusinessResourceNotFoundException("Plan price was not found"));
    }

    private void requireEffectivePrice(
            UUID tenantId,
            UUID planId,
            PlanPrice selectedPrice,
            Instant at) {
        Optional<PlanPrice> effectivePrice = planPriceDao
                .findLatestStartedPrices(tenantId, planId, at).stream()
                .findFirst()
                .filter(price -> price.getEffectiveUntil() == null
                        || price.getEffectiveUntil().isAfter(at));
        if (effectivePrice.isEmpty()) {
            throw new BusinessRuleViolationException("There is no active price at the selected time");
        }
        if (!effectivePrice.get().getId().equals(selectedPrice.getId())) {
            throw new BusinessRuleViolationException(
                    "The selected price is not effective at the selected time");
        }
    }

    private SubscriptionResponse toResponse(CustomerSubscription subscription) {
        Customer customer = subscription.getCustomer();
        Plan plan = subscription.getPlan();
        PlanPrice scheduledPrice = subscription.getScheduledPlanPrice();
        return new SubscriptionResponse(
                subscription.getId(),
                customer.getId(),
                customer.getFirstName() + " " + customer.getLastName(),
                customer.getEmail(),
                plan.getId(),
                plan.getName(),
                subscription.getStatus(),
                subscription.getBillingInterval(),
                subscription.getIntervalCount(),
                toPriceResponse(subscription.getPlanPrice()),
                scheduledPrice == null ? null : toPriceResponse(scheduledPrice),
                subscription.getStartDate(),
                subscription.getCurrentPeriodStart(),
                subscription.getCurrentPeriodEnd(),
                subscription.getNextBillingDate(),
                subscription.isCancelAtPeriodEnd());
    }

    private PlanPriceResponse toPriceResponse(PlanPrice price) {
        return new PlanPriceResponse(
                price.getId(),
                price.getAmountMinor(),
                price.getCurrency().trim(),
                price.getEffectiveFrom(),
                price.getEffectiveUntil());
    }

    private void validateCreateRequest(CreateSubscriptionRequest request) {
        if (request == null || request.customerId() == null
                || request.planId() == null || request.planPriceId() == null) {
            throw new BusinessRuleViolationException(
                    "Customer, plan, and plan price are required");
        }
    }

    private void requireCancelable(CustomerSubscription subscription) {
        if (!CANCELABLE_STATUSES.contains(subscription.getStatus())) {
            throw invalidTransition(subscription, "CANCELED");
        }
    }

    private void requireStatus(
            CustomerSubscription subscription,
            String expectedStatus,
            String message) {
        if (!expectedStatus.equals(subscription.getStatus())) {
            throw new BusinessRuleViolationException(message);
        }
    }

    private BusinessRuleViolationException invalidTransition(
            CustomerSubscription subscription,
            String targetStatus) {
        return new BusinessRuleViolationException(
                "Cannot transition subscription from "
                        + subscription.getStatus() + " to " + targetStatus);
    }
}
