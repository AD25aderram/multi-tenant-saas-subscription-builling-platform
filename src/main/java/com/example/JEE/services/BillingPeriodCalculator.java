package com.example.JEE.services;

import com.example.JEE.services.exception.BusinessRuleViolationException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

final class BillingPeriodCalculator {
    private BillingPeriodCalculator() {}

    static Instant nextPeriodEnd(Instant periodStart, String interval, int count, int anchorDay) {
        ZonedDateTime start = periodStart.atZone(ZoneOffset.UTC);
        ZonedDateTime end = switch (interval) {
            case "DAILY" -> start.plusDays(count);
            case "WEEKLY" -> start.plusWeeks(count);
            case "MONTHLY" -> start.plusMonths(count);
            case "YEARLY" -> start.plusYears(count);
            default -> throw new BusinessRuleViolationException("Unsupported billing interval");
        };
        if ("MONTHLY".equals(interval) || "YEARLY".equals(interval)) {
            end = end.withDayOfMonth(Math.min(anchorDay, end.toLocalDate().lengthOfMonth()));
        }
        return end.toInstant();
    }
}
