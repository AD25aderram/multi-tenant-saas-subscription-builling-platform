// One function per backend endpoint. Types mirror the Java DTO records.
import { request } from './client';

export type Role = 'TENANT_ADMIN' | 'TENANT_MANAGER' | 'TENANT_ACCOUNTANT';
export type Interval = 'DAILY' | 'WEEKLY' | 'MONTHLY' | 'YEARLY';
export interface Session { user_id: string; user_role: Role }

export interface CustomerInput { firstName: string; lastName: string; email: string; phone: string; companyName: string }
export interface Customer {
  id: string; firstName: string; lastName: string; email: string;
  phone: string | null; companyName: string | null; status: 'ACTIVE' | 'ARCHIVED';
}

export interface Price { id: string; amountMinor: number; currency: string; effectiveFrom: string; effectiveUntil: string | null }
export interface PlanInput { name: string; description: string; billingInterval: Interval; intervalCount: number }
export interface Plan {
  id: string; name: string; description: string | null; billingInterval: Interval; intervalCount: number;
  active: boolean; prices: Price[]; currentPrice: Price | null;
}
export interface PriceInput { amount: string; currency: string; effectiveFrom: string; effectiveUntil: string | null }

export interface Subscription {
  id: string; customerId: string; customerName: string; customerEmail: string; planId: string; planName: string;
  status: 'PENDING' | 'ACTIVE' | 'PAST_DUE' | 'CANCELED'; billingInterval: Interval; intervalCount: number;
  currentPrice: Price; scheduledPrice: Price | null; startDate: string;
  currentPeriodStart: string; currentPeriodEnd: string; nextBillingDate: string; cancelAtPeriodEnd: boolean;
}

export interface Invoice {
  id: string; invoiceNumber: string; customerName: string; issuedAt: string; dueDate: string;
  totalMinor: number; currency: string; status: 'DRAFT' | 'OPEN' | 'PAID' | 'OVERDUE' | 'VOID';
  periodStart: string; periodEnd: string;
}

export interface StripeStatus {
  stripeAccountId: string | null; onboardingStatus: 'NOT_STARTED' | 'PENDING' | 'COMPLETE';
  chargesEnabled: boolean; payoutsEnabled: boolean; detailsSubmitted: boolean; requirementsStatus: string | null;
}

export interface AuditEntry {
  id: string; createdAt: string; actorEmail: string | null; action: string; entityType: string;
  entityId: string | null; beforeState: string | null; afterState: string | null;
}
export interface AuditPage { content: AuditEntry[]; page: number; size: number; totalElements: number; totalPages: number }

export interface SignUpInput {
  tenantName: string; tenantSlug: string; tenantEmail: string; country: string; currency: string;
  timezone: string; adminEmail: string; password: string;
}

const id = encodeURIComponent;
const anonymous = { auth: false };

export const api = {
  register: (input: SignUpInput) => request<{ tenantId: string; adminUserId: string }>('POST', '/api/tenants/register', input, anonymous),
  signIn: (input: { tenantSlug: string; email: string; password: string }) => request<Session>('POST', '/api/auth/sign-in', input, anonymous),
  me: () => request<Session>('GET', '/api/auth/me', undefined, anonymous),
  logout: () => request<void>('POST', '/api/auth/logout', undefined, anonymous),
  requestPasswordReset: (input: { tenantSlug: string; email: string }) =>
    request<{ message: string }>('POST', '/api/auth/password-reset/request', input, anonymous),
  completePasswordReset: (input: { token: string; newPassword: string }) =>
    request<void>('POST', '/api/auth/password-reset/complete', input, anonymous),

  createUser: (input: { email: string; password: string; role: Role }) =>
    request<{ userId: string; email: string; role: Role }>('POST', '/api/users', input),

  customers: () => request<Customer[]>('GET', '/api/customers'),
  customer: (customerId: string) => request<Customer>('GET', `/api/customers/${id(customerId)}`),
  createCustomer: (input: CustomerInput) => request<Customer>('POST', '/api/customers', input),
  updateCustomer: (customerId: string, input: CustomerInput) => request<Customer>('PUT', `/api/customers/${id(customerId)}`, input),
  archiveCustomer: (customerId: string) => request<Customer>('PATCH', `/api/customers/${id(customerId)}/archive`),

  plans: () => request<Plan[]>('GET', '/api/plans'),
  createPlan: (input: PlanInput) => request<Plan>('POST', '/api/plans', input),
  updatePlan: (planId: string, input: PlanInput) => request<Plan>('PUT', `/api/plans/${id(planId)}`, input),
  deactivatePlan: (planId: string) => request<Plan>('PATCH', `/api/plans/${id(planId)}/deactivate`),
  addPrice: (planId: string, input: PriceInput) => request<Price>('POST', `/api/plans/${id(planId)}/prices`, input),
  validatePrice: (planId: string, priceId: string, at: string) =>
    request<Price>('GET', `/api/plans/${id(planId)}/prices/${id(priceId)}/validate?at=${id(at)}`),

  subscriptions: () => request<Subscription[]>('GET', '/api/subscriptions'),
  subscription: (subscriptionId: string) => request<Subscription>('GET', `/api/subscriptions/${id(subscriptionId)}`),
  subscribe: (input: { customerId: string; planId: string; planPriceId: string }) =>
    request<Subscription>('POST', '/api/subscriptions', input),
  schedulePrice: (subscriptionId: string, planPriceId: string) =>
    request<Subscription>('PATCH', `/api/subscriptions/${id(subscriptionId)}/price`, { planPriceId }),
  cancelAtPeriodEnd: (subscriptionId: string, enabled: boolean) =>
    request<Subscription>('PATCH', `/api/subscriptions/${id(subscriptionId)}/cancel-at-period-end`, { enabled }),
  cancelNow: (subscriptionId: string) => request<Subscription>('POST', `/api/subscriptions/${id(subscriptionId)}/cancel`),

  invoices: () => request<Invoice[]>('GET', '/api/invoices'),

  stripeStatus: () => request<StripeStatus>('GET', '/api/stripe/connect/status'),
  stripeOnboarding: () => request<{ url: string }>('POST', '/api/stripe/connect/onboarding'),
  stripeSynchronize: () => request<StripeStatus>('POST', '/api/stripe/connect/synchronize'),

  auditLogs: (page: number, size: number) => request<AuditPage>('GET', `/api/audit-logs?page=${page}&size=${size}`),
};
