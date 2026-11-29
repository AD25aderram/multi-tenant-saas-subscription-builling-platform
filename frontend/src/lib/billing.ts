import type { Invoice, Plan, Price } from '../api';

/** Same rule as PlanService: the latest price already started, unless it has ended. */
export function priceAt(plan: Plan | undefined, at: Date): Price | null {
  const latest = plan?.prices
    .filter(price => Date.parse(price.effectiveFrom) <= at.getTime())
    .sort((a, b) => Date.parse(b.effectiveFrom) - Date.parse(a.effectiveFrom))[0];
  if (!latest || (latest.effectiveUntil && Date.parse(latest.effectiveUntil) <= at.getTime())) return null;
  return latest;
}

/** Totals per currency; amounts in different currencies are never added together. */
export function totals(invoices: Invoice[]): [string, number][] {
  const sums = new Map<string, number>();
  for (const invoice of invoices) sums.set(invoice.currency, (sums.get(invoice.currency) ?? 0) + invoice.totalMinor);
  return [...sums.entries()];
}
