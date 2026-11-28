package com.example.JEE.services;

import com.example.JEE.dao.PlanDao;
import com.example.JEE.dao.PlanPriceDao;
import com.example.JEE.dao.TenantDao;
import com.example.JEE.dto.AddPlanPriceRequest;
import com.example.JEE.dto.PlanPriceResponse;
import com.example.JEE.dto.PlanRequest;
import com.example.JEE.dto.PlanResponse;
import com.example.JEE.entity.Plan;
import com.example.JEE.entity.PlanPrice;
import com.example.JEE.entity.Tenant;
import com.example.JEE.services.exception.BusinessResourceNotFoundException;
import com.example.JEE.services.exception.BusinessRuleViolationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlanService {
    private static final Set<String> BILLING_INTERVALS =
            Set.of("DAILY", "WEEKLY", "MONTHLY", "YEARLY");

    private final PlanDao planDao;
    private final PlanPriceDao planPriceDao;
    private final TenantDao tenantDao;
    private final CurrentTenantProvider currentTenantProvider;
    private final AuditService auditService;

    public PlanService(
            PlanDao planDao,
            PlanPriceDao planPriceDao,
            TenantDao tenantDao,
            CurrentTenantProvider currentTenantProvider,
            AuditService auditService) {
        this.planDao = planDao;
        this.planPriceDao = planPriceDao;
        this.tenantDao = tenantDao;
        this.currentTenantProvider = currentTenantProvider;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<PlanResponse> listPlans() {
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        Instant now = Instant.now();
        return planDao.findAllByTenant_IdOrderByCreatedAtDesc(tenantId).stream()
                .map(plan -> toResponse(plan, now))
                .toList();
    }

    @Transactional
    public PlanResponse createPlan(PlanRequest request) {
        validatePlan(request);
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        Tenant tenant = tenantDao.findById(tenantId)
                .orElseThrow(() -> new BusinessResourceNotFoundException("Tenant was not found"));

        Plan plan = new Plan();
        plan.setTenant(tenant);
        applyPlanRequest(plan, request);
        Plan savedPlan = planDao.save(plan);
        auditService.recordUserAction("PLAN_CREATED", "Plan", savedPlan.getId());
        return toResponse(savedPlan, Instant.now());
    }

    @Transactional
    public PlanResponse updatePlan(UUID planId, PlanRequest request) {
        validatePlan(request);
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        Plan plan = findPlanForUpdate(tenantId, planId);
        applyPlanRequest(plan, request);
        Plan savedPlan = planDao.save(plan);
        auditService.recordUserAction("PLAN_UPDATED", "Plan", savedPlan.getId());
        return toResponse(savedPlan, Instant.now());
    }

    @Transactional
    public PlanResponse deactivatePlan(UUID planId) {
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        Plan plan = findPlanForUpdate(tenantId, planId);
        plan.setActive(false);
        Plan savedPlan = planDao.save(plan);
        auditService.recordUserAction("PLAN_DEACTIVATED", "Plan", savedPlan.getId());
        return toResponse(savedPlan, Instant.now());
    }

    @Transactional
    public PlanPriceResponse addPrice(UUID planId, AddPlanPriceRequest request) {
        ValidatedPrice validated = validatePriceRequest(request);
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        Plan plan = findPlanForUpdate(tenantId, planId);
        if (!plan.isActive()) {
            throw new BusinessRuleViolationException("Cannot add a price to an inactive plan");
        }

        List<PlanPrice> existingPrices =
                planPriceDao.findAllByTenant_IdAndPlan_IdOrderByEffectiveFromDesc(tenantId, planId);
        if (!existingPrices.isEmpty()
                && !validated.effectiveFrom().isAfter(existingPrices.getFirst().getEffectiveFrom())) {
            throw new BusinessRuleViolationException(
                    "A new price must start after the most recently added price");
        }

        PlanPrice price = new PlanPrice();
        price.setTenant(plan.getTenant());
        price.setPlan(plan);
        price.setAmountMinor(validated.amountMinor());
        price.setCurrency(validated.currency());
        price.setEffectiveFrom(validated.effectiveFrom());
        price.setEffectiveUntil(validated.effectiveUntil());
        PlanPrice savedPrice = planPriceDao.save(price);
        auditService.recordUserAction("PLAN_PRICE_ADDED", "PlanPrice", savedPrice.getId());
        return toPriceResponse(savedPrice);
    }

    @Transactional(readOnly = true)
    public PlanPriceResponse validatePrice(UUID planId, UUID priceId, Instant at) {
        if (at == null) {
            throw new BusinessRuleViolationException("A date is required to validate a plan price");
        }
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        Plan plan = findPlan(tenantId, planId);
        if (!plan.isActive()) {
            throw new BusinessRuleViolationException("Prices for an inactive plan cannot be selected");
        }
        PlanPrice selectedPrice = planPriceDao.findByTenant_IdAndId(tenantId, priceId)
                .filter(price -> price.getPlan().getId().equals(planId))
                .orElseThrow(() -> new BusinessResourceNotFoundException("Plan price was not found"));
        PlanPrice effectivePrice = effectivePriceAt(tenantId, planId, at)
                .orElseThrow(() -> new BusinessRuleViolationException(
                        "There is no active price for the selected time"));
        if (!effectivePrice.getId().equals(selectedPrice.getId())) {
            throw new BusinessRuleViolationException(
                    "The selected price is not effective at the selected time");
        }
        return toPriceResponse(selectedPrice);
    }

    private Plan findPlan(UUID tenantId, UUID planId) {
        return planDao.findByTenant_IdAndId(tenantId, planId)
                .orElseThrow(() -> new BusinessResourceNotFoundException("Plan was not found"));
    }

    private Plan findPlanForUpdate(UUID tenantId, UUID planId) {
        return planDao.findByTenantIdAndPlanIdForUpdate(tenantId, planId)
                .orElseThrow(() -> new BusinessResourceNotFoundException("Plan was not found"));
    }

    private PlanResponse toResponse(Plan plan, Instant at) {
        UUID tenantId = plan.getTenant().getId();
        List<PlanPrice> prices = planPriceDao
                .findAllByTenant_IdAndPlan_IdOrderByEffectiveFromDesc(tenantId, plan.getId());
        PlanPrice currentPrice = plan.isActive()
                ? effectivePriceAt(tenantId, plan.getId(), at).orElse(null)
                : null;
        return new PlanResponse(
                plan.getId(),
                plan.getName(),
                plan.getDescription(),
                plan.getBillingInterval(),
                plan.getIntervalCount(),
                plan.isActive(),
                prices.stream().map(this::toPriceResponse).toList(),
                currentPrice == null ? null : toPriceResponse(currentPrice));
    }

    private Optional<PlanPrice> effectivePriceAt(UUID tenantId, UUID planId, Instant at) {
        return planPriceDao.findLatestStartedPrices(tenantId, planId, at).stream()
                .findFirst()
                .filter(price -> price.getEffectiveUntil() == null
                        || price.getEffectiveUntil().isAfter(at));
    }

    private PlanPriceResponse toPriceResponse(PlanPrice price) {
        return new PlanPriceResponse(
                price.getId(),
                price.getAmountMinor(),
                price.getCurrency().trim(),
                price.getEffectiveFrom(),
                price.getEffectiveUntil());
    }

    private void validatePlan(PlanRequest request) {
        if (request == null || isBlank(request.name()) || isBlank(request.billingInterval())) {
            throw new BusinessRuleViolationException("Plan name and billing interval are required");
        }
        if (request.name().trim().length() > 100) {
            throw new BusinessRuleViolationException("Plan name must be no longer than 100 characters");
        }
        if (request.intervalCount() <= 0) {
            throw new BusinessRuleViolationException("Interval count must be greater than zero");
        }
        if (!BILLING_INTERVALS.contains(
                request.billingInterval().trim().toUpperCase(Locale.ROOT))) {
            throw new BusinessRuleViolationException(
                    "Billing interval must be DAILY, WEEKLY, MONTHLY, or YEARLY");
        }
    }

    private void applyPlanRequest(Plan plan, PlanRequest request) {
        plan.setName(request.name().trim());
        plan.setDescription(isBlank(request.description()) ? null : request.description().trim());
        plan.setBillingInterval(request.billingInterval().trim().toUpperCase(Locale.ROOT));
        plan.setIntervalCount(request.intervalCount());
    }

    private ValidatedPrice validatePriceRequest(AddPlanPriceRequest request) {
        if (request == null || request.amount() == null || isBlank(request.currency())
                || request.effectiveFrom() == null) {
            throw new BusinessRuleViolationException(
                    "Amount, currency, and effective-from date are required");
        }
        if (request.amount().signum() < 0) {
            throw new BusinessRuleViolationException("Price amount cannot be negative");
        }

        String currencyCode = request.currency().trim().toUpperCase(Locale.ROOT);
        Currency currency;
        try {
            currency = Currency.getInstance(currencyCode);
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleViolationException("Currency must be a supported ISO 4217 code");
        }
        int fractionDigits = currency.getDefaultFractionDigits();
        if (fractionDigits < 0) {
            throw new BusinessRuleViolationException("Currency does not have a supported minor unit");
        }

        long amountMinor;
        try {
            amountMinor = request.amount()
                    .setScale(fractionDigits, RoundingMode.UNNECESSARY)
                    .movePointRight(fractionDigits)
                    .longValueExact();
        } catch (ArithmeticException exception) {
            throw new BusinessRuleViolationException(
                    "Price amount has too many decimal places or is too large");
        }
        if (request.effectiveUntil() != null
                && !request.effectiveUntil().isAfter(request.effectiveFrom())) {
            throw new BusinessRuleViolationException(
                    "Effective-until date must be after effective-from date");
        }
        return new ValidatedPrice(
                amountMinor,
                currencyCode,
                request.effectiveFrom(),
                request.effectiveUntil());
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record ValidatedPrice(
            long amountMinor,
            String currency,
            Instant effectiveFrom,
            Instant effectiveUntil) {}
}
