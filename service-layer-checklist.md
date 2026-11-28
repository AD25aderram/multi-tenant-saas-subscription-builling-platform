# Service Layer Implementation Checklist

This checklist is based on the architecture and business rules in
[saas-payment-platform.md](./saas-payment-platform.md). It defines the work to
complete in the service layer before building HTTP controllers.

## Scope and design principles

- Services implement business rules and transaction boundaries; they should not
  depend on Spring MVC or HTTP request/response types.
- Tenant-owned data must always be accessed in the current tenant's context.
- The database remains the final authority for foreign-key, uniqueness, and
  tenant-consistency constraints.
- Stripe and email integrations should be behind interfaces so services can be
  tested without calling external systems.
- This MVP uses one-time Stripe Checkout Sessions through Stripe Connect. It
  does not include platform subscription billing, automatic recurring Stripe
  charges, saved payment methods, or advanced dunning.

## Ordered implementation tasks

### 1. Foundation and tenant context

- [x] Provide a service-accessible source for the current tenant ID from the
  authenticated user's security context (`CurrentTenantProvider`).
- [ ] Scope tenant-owned lookups by the current tenant ID; do not trust a
  tenant ID supplied by a client.
- [x] Define common business exceptions and transaction boundaries.
- [x] Decide which operations need locking or idempotency protection.

Signup uses a single database transaction and relies on the database's unique
tenant-slug constraint rather than an application lock. It creates a
`NOT_STARTED` payment-account row without a Stripe account ID. Stripe account
provisioning is a separate, retry-safe operation and must not run inside the
signup transaction. Refresh-token rotation and revocation lock the token row
while updating it, preventing concurrent refresh requests from reusing a token.

**Complete when:** service-level tests prove a tenant cannot read or modify
another tenant's records.

### 2. Identity and tenant registration (`AuthService`)

- [x] Register a tenant, its first `TENANT_ADMIN` user, the `UserRole` link,
  and a `NOT_STARTED` tenant payment account.
- [x] Hash passwords.
- [x] Implement login and refresh-token rotation/revocation.
- [ ] Implement password-reset flows.
- [ ] Make external Stripe account creation retryable. Do not keep a database
  transaction open while waiting for Stripe network calls.
- [x] Audit sensitive registration and identity operations.

**Complete when:** registration and token flows have tests for invalid,
expired, revoked, and reused tokens.

Authentication uses `APP_JWT_SECRET`, a base64-encoded random key of at least
32 bytes, to sign HS256 access and refresh JWTs. Generate one for a local
PowerShell session with:

```powershell
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
$bytes = New-Object byte[] 32
$rng.GetBytes($bytes)
$env:APP_JWT_SECRET = [Convert]::ToBase64String($bytes)
$rng.Dispose()
```

The access token is short-lived and accepted from an HttpOnly cookie; the
refresh token is stored as a SHA-256 hash and rotated on use. Set
`AUTH_COOKIE_SECURE=false` only for local HTTP development; production should
use HTTPS and the secure-cookie default.

Identity audit entries cover successful sign-ins, failed sign-ins for known
tenants, refresh-token rotation and rejection of expired/revoked tokens, and
logout. Failed attempts do not store passwords, tokens, or the submitted email.

### 3. Customer management (`CustomerService`)

- [x] Create, update, archive, and list customers within the current tenant.
- [x] Reject attempts to read or change a customer belonging to another tenant.

**Complete when:** customer operations are covered by tenant-isolation tests.

### 4. Plans and price history (`PlanService`)

- [x] Create and update plans, add prices with effective dates, and deactivate
  plans.
- [x] Preserve historical prices; do not rewrite a price already used by a
  subscription or invoice.
- [x] Validate that selected prices are active for the relevant time period.

**Complete when:** price selection and effective-date rules are tested.

### 5. Customer subscriptions (`SubscriptionService`)

- [x] Subscribe a tenant's customer to an active plan and valid price belonging
  to the same tenant.
- [x] Support price changes and cancellation, including
  `cancel_at_period_end`.
- [x] Enforce the documented subscription state transitions.

**Complete:** integration tests cover cross-tenant combinations, invalid
transitions, price changes, and immediate and end-of-period cancellation.

### 6. Billing and invoices (`BillingService`)

- [x] Create the first invoice when a subscription starts and find renewals due
  for billing with an hourly scheduled job.
- [x] Create one invoice per subscription and billing period.
- [x] Snapshot the selected plan price into invoice line items.
- [x] Mark overdue invoices and support voiding.
- [x] Use transactions, locking, and the database uniqueness constraint to
  prevent duplicate invoices when jobs overlap or retry.

**Complete:** integration tests cover initial and renewal invoices, repeated
billing runs, overdue status, and past-due subscriptions.

### 7. Stripe Connect and payment attempts
(`StripeConnectService`, `PaymentService`)

- [x] Create onboarding links, synchronize connected-account status, and verify
  that an account is ready before collecting payment.
- [x] Create one-time Checkout Sessions and corresponding payment attempts
  using idempotency keys.
- [x] Automatically queue payment-link notifications for new OPEN invoices;
  defer them until Stripe Connect is ready.
- [x] Keep OVERDUE invoices out of this automation; tenant-manager follow-up
  for overdue invoices is a separate notification flow.
- [ ] Keep payment, invoice, and subscription state transitions consistent
  when processing verified webhook events (step 8).
- [x] Mock Stripe calls in tests and verify retries do not create duplicate
  payment attempts.

**Complete when:** account readiness, Checkout Session creation, and retry
behavior have tests that do not require live Stripe calls. The scheduled job
queues a payment-link notification for each new OPEN invoice once its tenant's
Stripe account is ready. `EmailSender` is an interface only; a provider must be
added before queued notifications are actually delivered.

Configure `STRIPE_SECRET_KEY` for Stripe API access. The onboarding return and
refresh URLs and Checkout success and cancel URLs can be overridden with
`STRIPE_ONBOARDING_RETURN_URL`, `STRIPE_ONBOARDING_REFRESH_URL`,
`STRIPE_CHECKOUT_SUCCESS_URL`, and `STRIPE_CHECKOUT_CANCEL_URL`. The Connect
account and onboarding-link calls use Accounts v2 with Stripe collecting fees
and losses, and provide connected accounts with the full Stripe Dashboard.
`STRIPE_API_VERSION` overrides the API version (default
`2026-11-18.endive`). Checkout redirects customers to separate public
success/cancel pages, not the tenant workspace. The success page is not proof of
payment; the signed webhook at `POST /api/stripe/webhook` updates payment and
invoice state. Configure `STRIPE_WEBHOOK_SECRET` with the signing secret from
the Stripe Connect webhook endpoint (or the Stripe CLI listener when testing
locally).

### 8. Webhook processing (`StripeWebhookService`)

- [x] Verify Stripe webhook signatures before changing payment state.
- [x] Record processed event IDs and handle duplicate delivery idempotently.
- [x] For verified Checkout success events, update payment and invoice state
  consistently in a transaction.
- [x] Handle asynchronous payment failure and expired Checkout Sessions without
  creating another invoice.
- [x] Expose a public webhook route that requires a valid Stripe signature.
- [ ] Define whether paying an overdue invoice should reactivate its subscription.

**Verified:** tests cover invalid signatures, duplicate delivery, and successful
payment/invoice transitions. Add focused failure and expiry tests.

### 9. Notifications and audit
(`NotificationService`, `EmailSender`, `AuditService`)

- [x] Define an email-sender interface so tests can use a fake or mock sender.
- [ ] Track notification states (`PENDING`, `SENT`, `FAILED`) and retry failed
  notifications.
- [ ] Ensure email retries do not create invoices or payment attempts.
- [ ] Record important actions in audit logs.

**Complete when:** notification retries and audit recording are tested without
calling an external email provider.

### 10. Service-level verification

- [ ] Add PostgreSQL integration tests for tenant isolation, foreign-key and
  state rules, duplicate billing, webhook idempotency, and payment retries.
- [ ] Verify service operations use appropriate transaction boundaries.
- [ ] Keep external Stripe and email calls mockable in tests.
- [ ] Confirm services do not depend on controllers, HTTP types, or web-layer
  concerns.

## Ready to build controllers when

Every service use case above has a clear transaction boundary, enforces its
tenant and business rules, and has tests for successful and important failure
cases. Controllers can then remain thin: validate/map incoming data, call a
service, and translate the result into an HTTP response.

The payment flow now creates Checkout attempts and treats Stripe's verified
webhook—not the browser return page—as the source of truth. Successful payment
events mark the payment `SUCCEEDED` and invoice `PAID`; subscription
reactivation rules and an email-sender provider remain follow-up work.