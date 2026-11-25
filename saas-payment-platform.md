# Multi-Tenant SaaS Payment Collection Platform

Architecture, data model and UML diagrams for the MVP.

> **Core rule:** the platform manages the billing workflow, but each **tenant is the merchant** receiving payments from its own **customers** through Stripe Connect.

## 1. Project overview

| Concept | Meaning |
|---|---|
| **Tenant** | A company using the platform |
| **Customer** | A person or company the tenant charges |
| **Plan / Plan price** | Tenant-defined offer, with versioned prices |
| **Customer subscription** | Business link between a customer and a plan price (not a Stripe Subscription) |
| **Invoice** | Amount owed by a customer for one billing period |
| **Payment** | One attempt to collect an invoice through a Stripe Checkout Session |

**MVP decisions**

1. Payment link sent by email; the customer pays manually via Stripe Checkout.
2. Each tenant receives its own payments through Stripe Connect (direct charges, to be validated).
3. Scope: customers, plans, subscriptions, invoices, payment links, payment tracking. Billing tenants for the platform itself is out of scope.

**Excluded:** platform subscription billing, usage-based billing, automatic recurring charges, saved payment methods, off-session payments, advanced dunning, microservices, Redis/Kafka.

**Stack:** Java 21, Spring Boot 3.x, Spring Security + JWT, Spring Data JPA/Hibernate, PostgreSQL, Flyway, Stripe Connect + Checkout, Spring Mail, Spring Scheduler, Springdoc OpenAPI, JUnit 5 / Mockito / Testcontainers, Docker, Micrometer / OpenTelemetry.

---

## 2. System architecture

```mermaid
flowchart TB
    FE["Tenant dashboard / frontend<br/>customers, plans, subscriptions, invoices, payments"]

    subgraph API["Spring Boot REST API (modular monolith)"]
        direction LR
        identity
        tenant
        customer
        catalog
        subscription
        billing
        payment
        stripe["integration.stripe"]
        notification
        audit
        common
    end

    DB[("PostgreSQL")]
    SCH["Scheduler<br/>due subscriptions, invoices,<br/>Checkout Sessions, emails"]
    STRIPE["Stripe Connect<br/>connected accounts, hosted Checkout,<br/>payments, webhooks"]
    MAIL["Email provider<br/>payment links, receipts, reminders"]
    CUST(["Tenant's customer"])

    FE --> API
    API --> DB
    SCH --> API
    API --> STRIPE
    STRIPE -- "webhooks" --> API
    API --> MAIL
    MAIL --> CUST
    CUST -- "pays via Checkout link" --> STRIPE
```

### Backend modules

| Module | Responsibility |
|---|---|
| `identity` | Login, JWT, refresh tokens, users and roles |
| `tenant` | Company workspace and tenant context |
| `customer` | Tenant's own customers |
| `catalog` | Tenant-defined plans and prices |
| `subscription` | Customer-to-plan subscriptions |
| `billing` | Billing dates, invoices and invoice lines |
| `payment` | Payment records, Checkout Sessions |
| `integration.stripe` | Connect onboarding, Stripe API, webhook handling |
| `notification` | Email templates, sending, retry |
| `audit` | Sensitive action history |
| `common` | Exceptions, validation, shared infrastructure |

### Module dependencies

```mermaid
flowchart LR
    identity --> tenant
    customer --> tenant
    catalog --> tenant
    subscription --> customer
    subscription --> catalog
    billing --> subscription
    payment --> billing
    payment --> stripe["integration.stripe"]
    stripe --> tenant
    notification --> billing
    notification --> payment
    audit -.-> identity
    common -.-> identity
    common -.-> billing
```

---

## 3. Entity-relationship diagrams (all columns)

Conventions: UUID primary keys, `timestamptz` dates, money as integer minor units with an explicit currency, Flyway migrations. Max lengths are given in the comments.

### 3.1 Tenant, identity and Stripe account

> Columns of `role`, `user_role`, `refresh_token` and `password_reset_token` are not specified in the source document; they are a reasonable proposal.

```mermaid
erDiagram
    tenant ||--o{ app_user : has
    tenant ||--|| tenant_payment_account : has
    app_user ||--o{ user_role : has
    role ||--o{ user_role : granted
    app_user ||--o{ refresh_token : owns
    app_user ||--o{ password_reset_token : requests

    tenant {
        uuid id PK
        varchar name "150, company name"
        varchar slug UK "63"
        varchar email "254, company contact"
        char country "2, ISO country code"
        char currency "3, default currency"
        varchar timezone "50, billing timezone"
        varchar status "ACTIVE, SUSPENDED"
        timestamptz created_at
        timestamptz updated_at
    }

    app_user {
        uuid id PK
        uuid tenant_id FK
        varchar email "254, UNIQUE with tenant_id"
        varchar password_hash "255, BCrypt or Argon2"
        varchar status "ACTIVE, DISABLED"
        timestamptz created_at
        timestamptz updated_at
    }

    role {
        uuid id PK
        varchar name UK "TENANT_ADMIN, TENANT_EMPLOYEE"
    }

    user_role {
        uuid user_id PK, FK
        uuid role_id PK, FK
    }

    refresh_token {
        uuid id PK
        uuid user_id FK
        varchar token_hash "proposed"
        timestamptz expires_at "proposed"
        timestamptz revoked_at "proposed, nullable"
        timestamptz created_at "proposed"
    }

    password_reset_token {
        uuid id PK
        uuid user_id FK
        varchar token_hash "proposed"
        timestamptz expires_at "proposed"
        timestamptz used_at "proposed, nullable"
        timestamptz created_at "proposed"
    }

    tenant_payment_account {
        uuid id PK
        uuid tenant_id FK, UK
        varchar stripe_account_id UK "100"
        varchar onboarding_status "30, NOT_STARTED, PENDING, COMPLETE"
        boolean charges_enabled
        boolean payouts_enabled
        boolean details_submitted
        varchar requirements_status "30"
        timestamptz created_at
        timestamptz updated_at
    }
```

### 3.2 Tenant business data: customers, plans, subscriptions

All tenant-owned tables carry `tenant_id`. Composite keys `UNIQUE (tenant_id, id)` and `FOREIGN KEY (tenant_id, x_id) REFERENCES x (tenant_id, id)` guarantee that related rows belong to the same tenant.

```mermaid
erDiagram
    tenant ||--o{ customer : owns
    tenant ||--o{ plan : defines
    plan ||--o{ plan_price : "has versions"
    customer ||--o{ customer_subscription : subscribes
    plan ||--o{ customer_subscription : "subscribed to"
    plan_price ||--o{ customer_subscription : "price locked"

    tenant {
        uuid id PK
    }

    customer {
        uuid id PK
        uuid tenant_id FK "UNIQUE (tenant_id, email)"
        varchar first_name "100"
        varchar last_name "100"
        varchar email "254"
        varchar phone "30, nullable"
        varchar company_name "150, nullable"
        varchar status "20, ACTIVE, ARCHIVED"
        timestamptz created_at
        timestamptz updated_at
    }

    plan {
        uuid id PK
        uuid tenant_id FK
        varchar name "100"
        text description "nullable"
        varchar billing_interval "20, MONTHLY, YEARLY, etc."
        integer interval_count "e.g. 1, 3, 12"
        boolean active
        timestamptz created_at
        timestamptz updated_at
    }

    plan_price {
        uuid id PK
        uuid tenant_id FK
        uuid plan_id FK
        bigint amount_minor "price in minor units"
        char currency "3, ISO 4217"
        timestamptz effective_from
        timestamptz effective_until "nullable"
        timestamptz created_at
    }

    customer_subscription {
        uuid id PK
        uuid tenant_id FK
        uuid customer_id FK
        uuid plan_id FK
        uuid plan_price_id FK
        uuid scheduled_plan_price_id FK "nullable, next billing period"
        varchar status "20, PENDING, ACTIVE, PAST_DUE, CANCELED"
        varchar billing_interval "subscription snapshot"
        integer interval_count "subscription snapshot"
        integer billing_anchor_day
        timestamptz start_date
        timestamptz current_period_start
        timestamptz current_period_end
        timestamptz next_billing_date
        boolean cancel_at_period_end
        bigint version "optimistic locking"
        timestamptz created_at
        timestamptz updated_at
    }
```

### 3.3 Billing, payments and infrastructure

```mermaid
erDiagram
    customer_subscription ||--o{ invoice : "billed per period"
    customer ||--o{ invoice : "owes"
    invoice ||--|{ invoice_line_item : contains
    invoice ||--o{ payment : "collected by attempts"
    customer ||--o{ notification : receives
    invoice ||--o{ notification : about
    payment ||--o{ notification : about
    tenant ||--o{ audit_log : records

    invoice {
        uuid id PK
        uuid tenant_id FK
        uuid customer_id FK
        uuid subscription_id FK
        varchar invoice_number "50, UNIQUE per tenant"
        varchar status "20, DRAFT, OPEN, PAID, OVERDUE, VOID"
        timestamptz period_start "UNIQUE (subscription_id, period_start, period_end)"
        timestamptz period_end
        bigint subtotal_minor
        bigint tax_minor
        bigint total_minor
        char currency "3"
        timestamptz due_date
        timestamptz paid_at "nullable"
        bigint version "optimistic locking"
        timestamptz created_at
        timestamptz updated_at
    }

    invoice_line_item {
        uuid id PK
        uuid tenant_id FK "recommended addition"
        uuid invoice_id FK
        varchar description "255"
        bigint quantity
        bigint unit_amount_minor "price snapshot"
        bigint amount_minor
        timestamptz created_at
    }

    payment {
        uuid id PK
        uuid tenant_id FK
        uuid invoice_id FK "UNIQUE (invoice_id, attempt_number)"
        integer attempt_number "1, 2, 3..."
        bigint amount_minor
        char currency "3"
        varchar status "20, PENDING, SUCCEEDED, FAILED, EXPIRED, CANCELED, REFUNDED"
        varchar stripe_checkout_session_id UK "100"
        varchar stripe_payment_intent_id UK "100, nullable"
        text checkout_url "temporary payment link"
        timestamptz expires_at
        timestamptz paid_at "nullable"
        varchar failure_reason "255, nullable"
        varchar idempotency_key UK "100"
        timestamptz created_at
        timestamptz updated_at
    }

    notification {
        uuid id PK
        uuid tenant_id FK
        uuid customer_id FK
        uuid invoice_id FK "nullable"
        uuid payment_id FK "nullable"
        varchar type "30, PAYMENT_LINK, PAYMENT_SUCCESS, PAYMENT_FAILED, REMINDER"
        varchar recipient_email "254"
        varchar status "20, PENDING, SENT, FAILED"
        integer retry_count
        timestamptz sent_at "nullable"
        timestamptz created_at
    }

    processed_webhook_event {
        uuid id PK
        varchar stripe_event_id UK "100"
        varchar connected_account_id "100"
        varchar event_type "100"
        timestamptz processed_at
    }

    audit_log {
        uuid id PK
        uuid tenant_id FK
        uuid user_id FK
        varchar action
        varchar entity_type
        uuid entity_id
        jsonb before_state
        jsonb after_state
        timestamptz created_at
    }

    tenant {
        uuid id PK
    }

    customer {
        uuid id PK
    }

    customer_subscription {
        uuid id PK
    }
```

> `processed_webhook_event` is global (not tenant-owned): it deduplicates events received by the platform. `audit_log` column types are inferred from the field list in the source.

---

## 4. Class diagrams

### 4.1 Domain model

```mermaid
classDiagram
    direction TB

    class Tenant {
        -UUID id
        -String name
        -String slug
        -String email
        -String country
        -String currency
        -String timezone
        -TenantStatus status
        -Instant createdAt
        -Instant updatedAt
        +suspend()
        +activate()
    }

    class AppUser {
        -UUID id
        -UUID tenantId
        -String email
        -String passwordHash
        -UserStatus status
        -Instant createdAt
        -Instant updatedAt
        +disable()
        +hasRole(RoleName) boolean
    }

    class Role {
        -UUID id
        -RoleName name
    }

    class RefreshToken {
        -UUID id
        -UUID userId
        -String tokenHash
        -Instant expiresAt
        -Instant revokedAt
        +isActive() boolean
        +revoke()
    }

    class PasswordResetToken {
        -UUID id
        -UUID userId
        -String tokenHash
        -Instant expiresAt
        -Instant usedAt
        +consume()
    }

    class TenantPaymentAccount {
        -UUID id
        -UUID tenantId
        -String stripeAccountId
        -OnboardingStatus onboardingStatus
        -boolean chargesEnabled
        -boolean payoutsEnabled
        -boolean detailsSubmitted
        -String requirementsStatus
        -Instant createdAt
        -Instant updatedAt
        +isReady() boolean
        +applyStripeAccountUpdate()
    }

    class Customer {
        -UUID id
        -UUID tenantId
        -String firstName
        -String lastName
        -String email
        -String phone
        -String companyName
        -CustomerStatus status
        -Instant createdAt
        -Instant updatedAt
        +archive()
    }

    class Plan {
        -UUID id
        -UUID tenantId
        -String name
        -String description
        -BillingInterval billingInterval
        -int intervalCount
        -boolean active
        -Instant createdAt
        -Instant updatedAt
        +priceAt(Instant) PlanPrice
        +deactivate()
    }

    class PlanPrice {
        -UUID id
        -UUID tenantId
        -UUID planId
        -long amountMinor
        -String currency
        -Instant effectiveFrom
        -Instant effectiveUntil
        -Instant createdAt
    }

    class CustomerSubscription {
        -UUID id
        -UUID tenantId
        -UUID customerId
        -UUID planId
        -UUID planPriceId
        -SubscriptionStatus status
        -Instant startDate
        -Instant currentPeriodStart
        -Instant currentPeriodEnd
        -Instant nextBillingDate
        -boolean cancelAtPeriodEnd
        -long version
        -Instant createdAt
        -Instant updatedAt
        +activate()
        +markPastDue()
        +cancel()
        +advancePeriod()
        +isDue(Instant) boolean
    }

    class Invoice {
        -UUID id
        -UUID tenantId
        -UUID customerId
        -UUID subscriptionId
        -String invoiceNumber
        -InvoiceStatus status
        -Instant periodStart
        -Instant periodEnd
        -long subtotalMinor
        -long taxMinor
        -long totalMinor
        -String currency
        -Instant dueDate
        -Instant paidAt
        -long version
        -Instant createdAt
        -Instant updatedAt
        +open()
        +markPaid(Instant)
        +markOverdue()
        +voidInvoice()
        +canCreatePaymentAttempt() boolean
    }

    class InvoiceLineItem {
        -UUID id
        -UUID tenantId
        -UUID invoiceId
        -String description
        -long quantity
        -long unitAmountMinor
        -long amountMinor
        -Instant createdAt
    }

    class Payment {
        -UUID id
        -UUID tenantId
        -UUID invoiceId
        -int attemptNumber
        -long amountMinor
        -String currency
        -PaymentStatus status
        -String stripeCheckoutSessionId
        -String stripePaymentIntentId
        -String checkoutUrl
        -Instant expiresAt
        -Instant paidAt
        -String failureReason
        -String idempotencyKey
        -Instant createdAt
        -Instant updatedAt
        +succeed(Instant)
        +fail(String)
        +expire()
        +cancel()
    }

    class Notification {
        -UUID id
        -UUID tenantId
        -UUID customerId
        -UUID invoiceId
        -UUID paymentId
        -NotificationType type
        -String recipientEmail
        -NotificationStatus status
        -int retryCount
        -Instant sentAt
        -Instant createdAt
        +markSent()
        +markFailed()
    }

    class ProcessedWebhookEvent {
        -UUID id
        -String stripeEventId
        -String connectedAccountId
        -String eventType
        -Instant processedAt
    }

    class AuditLog {
        -UUID id
        -UUID tenantId
        -UUID userId
        -String action
        -String entityType
        -UUID entityId
        -String beforeState
        -String afterState
        -Instant createdAt
    }

    class TenantStatus { <<enumeration>> ACTIVE SUSPENDED }
    class UserStatus { <<enumeration>> ACTIVE DISABLED }
    class RoleName { <<enumeration>> TENANT_ADMIN TENANT_EMPLOYEE }
    class OnboardingStatus { <<enumeration>> NOT_STARTED PENDING COMPLETE }
    class CustomerStatus { <<enumeration>> ACTIVE ARCHIVED }
    class BillingInterval { <<enumeration>> MONTHLY YEARLY }
    class SubscriptionStatus { <<enumeration>> PENDING ACTIVE PAST_DUE CANCELED }
    class InvoiceStatus { <<enumeration>> DRAFT OPEN PAID OVERDUE VOID }
    class PaymentStatus { <<enumeration>> PENDING SUCCEEDED FAILED EXPIRED CANCELED REFUNDED }
    class NotificationType { <<enumeration>> PAYMENT_LINK PAYMENT_SUCCESS PAYMENT_FAILED REMINDER }
    class NotificationStatus { <<enumeration>> PENDING SENT FAILED }

    Tenant "1" --> "*" AppUser
    Tenant "1" --> "*" Customer
    Tenant "1" --> "*" Plan
    Tenant "1" --> "1" TenantPaymentAccount
    Tenant "1" --> "*" AuditLog
    AppUser "*" --> "*" Role
    AppUser "1" --> "*" RefreshToken
    AppUser "1" --> "*" PasswordResetToken
    Plan "1" --> "*" PlanPrice
    Customer "1" --> "*" CustomerSubscription
    Plan "1" --> "*" CustomerSubscription
    PlanPrice "1" --> "*" CustomerSubscription
    CustomerSubscription "1" --> "*" Invoice
    Customer "1" --> "*" Invoice
    Invoice "1" *-- "1..*" InvoiceLineItem
    Invoice "1" --> "*" Payment
    Customer "1" --> "*" Notification
    Invoice "1" --> "*" Notification
    Payment "1" --> "*" Notification

    Tenant ..> TenantStatus
    AppUser ..> UserStatus
    Role ..> RoleName
    TenantPaymentAccount ..> OnboardingStatus
    Customer ..> CustomerStatus
    Plan ..> BillingInterval
    CustomerSubscription ..> SubscriptionStatus
    Invoice ..> InvoiceStatus
    Payment ..> PaymentStatus
    Notification ..> NotificationType
    Notification ..> NotificationStatus
```

### 4.2 Application layer (services, scheduler, Stripe integration)

Proposed structure; class names are illustrative.

```mermaid
classDiagram
    direction LR

    class TenantContext {
        +currentTenantId() UUID
    }

    class AuthService {
        +register(RegisterRequest) Tenant
        +login(LoginRequest) TokenPair
        +refresh(String) TokenPair
        +requestPasswordReset(String)
        +resetPassword(String, String)
    }

    class CustomerService {
        +create(CustomerDto) Customer
        +update(UUID, CustomerDto) Customer
        +archive(UUID)
        +list() List~Customer~
    }

    class PlanService {
        +createPlan(PlanDto) Plan
        +addPrice(UUID, PriceDto) PlanPrice
        +deactivate(UUID)
    }

    class SubscriptionService {
        +subscribe(UUID customerId, UUID planId, UUID planPriceId) CustomerSubscription
        +schedulePriceChange(UUID subscriptionId, UUID newPriceId)
        +setCancelAtPeriodEnd(UUID subscriptionId, boolean enabled)
        +cancelImmediately(UUID subscriptionId)
        +confirmPayment(UUID subscriptionId)
        +markInvoiceOverdue(UUID subscriptionId)
        +advancePeriod(UUID subscriptionId, Instant at)
    }

    class BillingService {
        +generateDueInvoices(Instant now)
        +generateInvoice(CustomerSubscription) Invoice
        +voidInvoice(UUID)
        +markOverdueInvoices(Instant now)
    }

    class PaymentService {
        +createPaymentAttempt(UUID invoiceId) Payment
        +handleCheckoutCompleted(StripeEvent)
        +handleCheckoutExpired(StripeEvent)
        +handlePaymentFailed(StripeEvent)
    }

    class StripeConnectService {
        +createConnectedAccount(Tenant) String
        +createOnboardingLink(UUID tenantId) String
        +syncAccountStatus(String accountId)
        +assertReady(UUID tenantId)
    }

    class StripeCheckoutClient {
        +createCheckoutSession(String accountId, Invoice, String idempotencyKey) CheckoutSession
    }

    class StripeWebhookController {
        +receive(String payload, String signature)
    }

    class WebhookEventProcessor {
        +verifySignature(String, String) StripeEvent
        +isDuplicate(String eventId) boolean
        +process(StripeEvent)
    }

    class NotificationService {
        +sendPaymentLink(Invoice, Payment)
        +sendPaymentConfirmation(Payment)
        +sendFailureNotice(Payment)
        +sendReminder(Invoice)
        +retryFailed()
    }

    class EmailSender {
        <<interface>>
        +send(EmailMessage)
    }

    class AuditService {
        +record(action, entityType, entityId, before, after)
    }

    class BillingScheduler {
        +runBillingCycle()
        +runOverdueCheck()
        +runEmailRetry()
    }

    class SpringMailSender
    class TenantFilter

    AuthService --> AuditService
    CustomerService --> TenantContext
    PlanService --> TenantContext
    SubscriptionService --> TenantContext
    SubscriptionService --> AuditService
    BillingScheduler --> BillingService
    BillingScheduler --> PaymentService
    BillingScheduler --> NotificationService
    BillingService --> SubscriptionService
    PaymentService --> StripeConnectService
    PaymentService --> StripeCheckoutClient
    PaymentService --> NotificationService
    StripeWebhookController --> WebhookEventProcessor
    WebhookEventProcessor --> PaymentService
    WebhookEventProcessor --> StripeConnectService
    NotificationService --> EmailSender
    SpringMailSender ..|> EmailSender
    TenantFilter --> TenantContext
```

---

## 5. Sequence diagrams

### 5.1 Tenant onboarding (Stripe Connect)

```mermaid
sequenceDiagram
    actor Admin as Tenant admin
    participant API as Spring Boot API
    participant DB as PostgreSQL
    participant S as Stripe

    Admin->>API: Register company
    API->>DB: Insert tenant and TENANT_ADMIN user
    API->>S: Create connected account
    S-->>API: stripe_account_id
    API->>DB: Insert tenant_payment_account (NOT_STARTED)
    API->>S: Create onboarding link
    S-->>API: Onboarding URL
    API-->>Admin: Redirect to Stripe hosted onboarding
    Admin->>S: Complete onboarding
    S-->>API: Webhook account.updated
    API->>API: Verify signature, deduplicate
    API->>DB: Update charges_enabled, payouts_enabled, details_submitted, requirements_status
    alt Capabilities active and requirements satisfied
        API->>DB: onboarding_status = COMPLETE
    else Requirements outstanding
        API->>DB: onboarding_status = PENDING
    end
```

### 5.2 Automated billing and payment-link delivery

```mermaid
sequenceDiagram
    participant SCH as Billing scheduler
    participant BIL as BillingService
    participant PAY as PaymentService
    participant DB as PostgreSQL
    participant S as Stripe (connected account)
    participant NOT as NotificationService
    actor C as Customer

    SCH->>BIL: Find subscriptions with next_billing_date due
    BIL->>DB: Select due subscriptions (locked)
    loop each due subscription
        BIL->>DB: Insert invoice + invoice_line_items (price snapshot)
        Note over BIL,DB: UNIQUE(subscription_id, period_start, period_end) prevents duplicates
        BIL->>PAY: createPaymentAttempt(invoice)
        PAY->>DB: Check tenant account is ready
        PAY->>S: Create Checkout Session (Stripe-Account header, idempotency key)
        S-->>PAY: session id, checkout url, expires_at
        PAY->>DB: Insert payment (PENDING, attempt_number)
        PAY->>NOT: Queue PAYMENT_LINK email
        NOT->>DB: Insert notification (PENDING)
        NOT-->>C: Email with Checkout link
        NOT->>DB: notification SENT
    end
```

### 5.3 Customer pays and webhook processing

```mermaid
sequenceDiagram
    actor C as Customer
    participant S as Stripe Checkout
    participant WH as StripeWebhookController
    participant P as WebhookEventProcessor
    participant DB as PostgreSQL
    participant N as NotificationService

    C->>S: Open payment link and pay
    S-->>C: Redirect to success page (UX only)
    S->>WH: Webhook checkout.session.completed
    WH->>P: payload + signature
    P->>P: Verify signature
    P->>DB: Insert processed_webhook_event (UNIQUE stripe_event_id)
    alt Event already processed
        P-->>WH: Ignore (idempotent)
    else New event
        P->>DB: Resolve tenant by connected_account_id
        P->>DB: payment = SUCCEEDED, paid_at, payment_intent_id
        P->>DB: invoice = PAID, paid_at
        P->>DB: subscription: advance period, next_billing_date
        P->>N: Send payment confirmation
        N-->>C: Confirmation email
    end
    WH-->>S: 200 OK
```

### 5.4 Failed or expired payment attempt

```mermaid
sequenceDiagram
    participant S as Stripe
    participant API as Spring Boot API
    participant DB as PostgreSQL
    participant N as NotificationService
    actor C as Customer

    alt Payment fails
        S->>API: Webhook payment failed
        API->>DB: payment = FAILED, failure_reason
        API->>N: Send PAYMENT_FAILED
    else Session expires
        S->>API: Webhook checkout.session.expired
        API->>DB: payment = EXPIRED
    end

    Note over API,DB: Invoice stays OPEN or OVERDUE. No second invoice is created.

    API->>DB: Invoice unpaid? Create payment attempt n+1
    API->>S: New Checkout Session
    S-->>API: New session and URL
    API->>DB: Insert payment (attempt_number + 1)
    API->>N: Send new PAYMENT_LINK
    N-->>C: Email with new link
```

---

## 6. State machines

### 6.1 Customer subscription

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> ACTIVE: first activation
    ACTIVE --> PAST_DUE: invoice overdue
    PAST_DUE --> ACTIVE: invoice paid
    ACTIVE --> CANCELED: canceled / period end
    PAST_DUE --> CANCELED: canceled
    CANCELED --> [*]
```

### 6.2 Invoice

```mermaid
stateDiagram-v2
    [*] --> DRAFT
    DRAFT --> OPEN: finalized
    OPEN --> PAID: payment succeeded
    OPEN --> OVERDUE: due date passed
    OVERDUE --> PAID: payment succeeded
    OPEN --> VOID: voided
    OVERDUE --> VOID: voided
    PAID --> [*]
    VOID --> [*]
```

### 6.3 Payment attempt

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> SUCCEEDED: checkout completed
    PENDING --> FAILED: payment failed
    PENDING --> EXPIRED: session expired
    PENDING --> CANCELED: canceled
    SUCCEEDED --> REFUNDED: refund
    SUCCEEDED --> [*]
    FAILED --> [*]
    EXPIRED --> [*]
    CANCELED --> [*]
    REFUNDED --> [*]
```

### 6.4 Tenant payment account (Stripe onboarding)

```mermaid
stateDiagram-v2
    [*] --> NOT_STARTED: tenant registered
    NOT_STARTED --> PENDING: onboarding link opened
    PENDING --> COMPLETE: charges enabled and requirements met
    COMPLETE --> PENDING: new requirements from Stripe
```

---

## 7. Business rules (invariants)

| Rule | Reason |
|---|---|
| Every tenant-owned record belongs to one tenant | Data isolation |
| A customer can only subscribe to a plan from the same tenant | Data integrity |
| A tenant needs a ready connected account before collecting payments | Payment readiness |
| Plan price changes never rewrite old prices | Historical accuracy |
| One invoice per subscription and billing period | Prevent duplicate billing |
| Several payment attempts may belong to one invoice | Retry handling |
| One successful payment settles an invoice | Financial consistency |
| Only verified Stripe events confirm payment | Payment security |
| Webhook event IDs are unique | Idempotency |
| Emails can be retried without creating another invoice | Reliability |
| Money is integer minor units with an explicit currency | Monetary precision |

**Isolation layers:** Hibernate tenant filter, composite foreign keys on `(tenant_id, id)`, optional PostgreSQL Row-Level Security, and explicit cross-tenant integration tests.

---

## 8. Stripe Connect notes

- Starting design: **direct charges**, with the Checkout Session created in the connected account's context. Validate fee, refund, dispute and negative-balance responsibilities, and country and currency support, before going live.
- Never store card numbers or CVCs. Store only references and account state: `stripe_account_id`, onboarding flags, Checkout Session ID, PaymentIntent ID, and optionally a Stripe Customer ID.
- The success-page redirect is UX only. Webhooks are the source of truth.
- Do not create recurring Stripe Subscriptions in this MVP. The application generates an invoice and a new one-time Checkout Session each period.

---

## 9. Development roadmap

1. **Foundation and tenant isolation:** registration, login, JWT and refresh tokens, tenant context, RBAC, cross-tenant tests.
2. **Customers and plans:** customer CRUD, plan CRUD, price versioning, subscriptions.
3. **Billing engine:** billing dates, invoice generation and lines, invoice states, duplicate prevention.
4. **Stripe Connect:** onboarding, readiness tracking, Checkout Sessions, webhook verification, payment sync.
5. **Email notifications:** payment links, confirmations, failures, expiry and overdue reminders, retries.
6. **Production readiness:** audit logging, platform administration, Docker Compose, CI/CD, monitoring, security and integration testing.

---

## 10. Rendering to PDF

```bash
# Option 1: Mermaid CLI + Pandoc
npm i -g @mermaid-js/mermaid-cli
mmdc -i saas-payment-platform.md -o rendered.md
pandoc rendered.md -o saas-payment-platform.pdf

# Option 2: VS Code "Markdown Preview Mermaid Support" + "Markdown PDF"
```
