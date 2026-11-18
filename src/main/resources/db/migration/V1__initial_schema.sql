BEGIN;

CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TABLE IF NOT EXISTS tenants (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name varchar(150) NOT NULL,
    slug varchar(63) NOT NULL UNIQUE,
    email varchar(254) NOT NULL,
    country char(2) NOT NULL,
    currency char(3) NOT NULL,
    timezone varchar(50) NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'ACTIVE',
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT chk_tenant_status CHECK (status IN ('ACTIVE', 'SUSPENDED'))
);

CREATE TABLE IF NOT EXISTS app_users (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    email varchar(254) NOT NULL,
    password_hash varchar(255) NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'ACTIVE',
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, id),
    UNIQUE (tenant_id, email),
    CONSTRAINT chk_app_user_status CHECK (status IN ('ACTIVE', 'DISABLED'))
);

CREATE TABLE IF NOT EXISTS roles (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name varchar(50) NOT NULL UNIQUE,
    CONSTRAINT chk_role_name CHECK (name IN ('TENANT_ADMIN', 'TENANT_MANAGER', 'TENANT_ACCOUNTANT'))
);

CREATE TABLE IF NOT EXISTS user_roles (
    user_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    role_id uuid NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE IF NOT EXISTS refresh_tokens (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    token_hash varchar(255) NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    token_hash varchar(255) NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL,
    used_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS tenant_payment_accounts (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL UNIQUE REFERENCES tenants(id) ON DELETE CASCADE,
    stripe_account_id varchar(100) NOT NULL UNIQUE,
    onboarding_status varchar(30) NOT NULL DEFAULT 'NOT_STARTED',
    charges_enabled boolean NOT NULL DEFAULT false,
    payouts_enabled boolean NOT NULL DEFAULT false,
    details_submitted boolean NOT NULL DEFAULT false,
    requirements_status varchar(30),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT chk_onboarding_status CHECK (
        onboarding_status IN ('NOT_STARTED', 'PENDING', 'COMPLETE')
    )
);

CREATE TABLE IF NOT EXISTS customers (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    first_name varchar(100) NOT NULL,
    last_name varchar(100) NOT NULL,
    email varchar(254) NOT NULL,
    phone varchar(30),
    company_name varchar(150),
    status varchar(20) NOT NULL DEFAULT 'ACTIVE',
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, id),
    UNIQUE (tenant_id, email),
    CONSTRAINT chk_customer_status CHECK (status IN ('ACTIVE', 'ARCHIVED'))
);

CREATE TABLE IF NOT EXISTS plans (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    name varchar(100) NOT NULL,
    description text,
    billing_interval varchar(20) NOT NULL,
    interval_count integer NOT NULL,
    active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, id),
    CONSTRAINT chk_billing_interval CHECK (
        billing_interval IN ('MONTHLY', 'YEARLY', 'WEEKLY', 'DAILY')
    ),
    CONSTRAINT chk_interval_count CHECK (interval_count > 0)
);

CREATE TABLE IF NOT EXISTS plan_prices (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    plan_id uuid NOT NULL,
    amount_minor bigint NOT NULL,
    currency char(3) NOT NULL,
    effective_from timestamptz NOT NULL,
    effective_until timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, id),
    UNIQUE (tenant_id, id, plan_id),
    FOREIGN KEY (tenant_id, plan_id) REFERENCES plans(tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT chk_amount_minor CHECK (amount_minor >= 0),
    CONSTRAINT chk_effective_period CHECK (
        effective_until IS NULL OR effective_until >= effective_from
    )
);

CREATE TABLE IF NOT EXISTS customer_subscriptions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    customer_id uuid NOT NULL,
    plan_id uuid NOT NULL,
    plan_price_id uuid NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'PENDING',
    start_date timestamptz NOT NULL,
    current_period_start timestamptz NOT NULL,
    current_period_end timestamptz NOT NULL,
    next_billing_date timestamptz NOT NULL,
    cancel_at_period_end boolean NOT NULL DEFAULT false,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, id),
    FOREIGN KEY (tenant_id, customer_id) REFERENCES customers(tenant_id, id),
    FOREIGN KEY (tenant_id, plan_id) REFERENCES plans(tenant_id, id),
    FOREIGN KEY (tenant_id, plan_price_id, plan_id) REFERENCES plan_prices(tenant_id, id, plan_id),
    CONSTRAINT chk_subscription_status CHECK (
        status IN ('PENDING', 'ACTIVE', 'PAST_DUE', 'CANCELED')
    ),
    CONSTRAINT chk_subscription_period CHECK (
        current_period_end >= current_period_start
    )
);

CREATE TABLE IF NOT EXISTS invoices (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    customer_id uuid NOT NULL,
    subscription_id uuid NOT NULL,
    invoice_number varchar(50) NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'DRAFT',
    period_start timestamptz NOT NULL,
    period_end timestamptz NOT NULL,
    subtotal_minor bigint NOT NULL,
    tax_minor bigint NOT NULL,
    total_minor bigint NOT NULL,
    currency char(3) NOT NULL,
    due_date timestamptz NOT NULL,
    paid_at timestamptz,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, id),
    UNIQUE (tenant_id, invoice_number),
    UNIQUE (subscription_id, period_start, period_end),
    FOREIGN KEY (tenant_id, customer_id) REFERENCES customers(tenant_id, id),
    FOREIGN KEY (tenant_id, subscription_id) REFERENCES customer_subscriptions(tenant_id, id),
    CONSTRAINT chk_invoice_status CHECK (
        status IN ('DRAFT', 'OPEN', 'PAID', 'OVERDUE', 'VOID')
    ),
    CONSTRAINT chk_invoice_period CHECK (period_end >= period_start),
    CONSTRAINT chk_invoice_amounts CHECK (
        subtotal_minor >= 0 AND tax_minor >= 0 AND total_minor >= 0
    )
);

CREATE TABLE IF NOT EXISTS invoice_line_items (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    invoice_id uuid NOT NULL,
    description varchar(255) NOT NULL,
    quantity bigint NOT NULL,
    unit_amount_minor bigint NOT NULL,
    amount_minor bigint NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY (tenant_id, invoice_id) REFERENCES invoices(tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT chk_line_quantity CHECK (quantity > 0),
    CONSTRAINT chk_line_amounts CHECK (
        unit_amount_minor >= 0 AND amount_minor >= 0
    )
);

CREATE TABLE IF NOT EXISTS payments (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    invoice_id uuid NOT NULL,
    attempt_number integer NOT NULL,
    amount_minor bigint NOT NULL,
    currency char(3) NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'PENDING',
    stripe_checkout_session_id varchar(100) NOT NULL UNIQUE,
    stripe_payment_intent_id varchar(100) UNIQUE,
    checkout_url text,
    expires_at timestamptz NOT NULL,
    paid_at timestamptz,
    failure_reason varchar(255),
    idempotency_key varchar(100) NOT NULL UNIQUE,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, id),
    UNIQUE (invoice_id, attempt_number),
    FOREIGN KEY (tenant_id, invoice_id) REFERENCES invoices(tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT chk_attempt_number CHECK (attempt_number > 0),
    CONSTRAINT chk_payment_amount CHECK (amount_minor >= 0),
    CONSTRAINT chk_payment_status CHECK (
        status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'EXPIRED', 'CANCELED', 'REFUNDED')
    )
);

CREATE TABLE IF NOT EXISTS notifications (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    customer_id uuid NOT NULL,
    invoice_id uuid,
    payment_id uuid,
    type varchar(30) NOT NULL,
    recipient_email varchar(254) NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'PENDING',
    retry_count integer NOT NULL DEFAULT 0,
    sent_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY (tenant_id, customer_id) REFERENCES customers(tenant_id, id),
    FOREIGN KEY (tenant_id, invoice_id) REFERENCES invoices(tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, payment_id) REFERENCES payments(tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT chk_notification_type CHECK (
        type IN ('PAYMENT_LINK', 'PAYMENT_SUCCESS', 'PAYMENT_FAILED', 'REMINDER')
    ),
    CONSTRAINT chk_notification_status CHECK (
        status IN ('PENDING', 'SENT', 'FAILED')
    ),
    CONSTRAINT chk_retry_count CHECK (retry_count >= 0)
);

CREATE TABLE IF NOT EXISTS processed_webhook_events (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    stripe_event_id varchar(100) NOT NULL UNIQUE,
    connected_account_id varchar(100) NOT NULL,
    event_type varchar(100) NOT NULL,
    processed_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS audit_logs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id uuid NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    user_id uuid,
    action varchar(255) NOT NULL,
    entity_type varchar(255) NOT NULL,
    entity_id uuid,
    before_state jsonb,
    after_state jsonb,
    created_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY (tenant_id, user_id) REFERENCES app_users(tenant_id, id)
);

CREATE INDEX IF NOT EXISTS idx_app_users_tenant_email ON app_users(tenant_id, email);
CREATE INDEX IF NOT EXISTS idx_customers_tenant_status ON customers(tenant_id, status);
CREATE INDEX IF NOT EXISTS idx_plans_tenant_active ON plans(tenant_id, active);
CREATE INDEX IF NOT EXISTS idx_plan_prices_plan_effective ON plan_prices(plan_id, effective_from);
CREATE INDEX IF NOT EXISTS idx_subscriptions_tenant_status ON customer_subscriptions(tenant_id, status);
CREATE INDEX IF NOT EXISTS idx_subscriptions_next_billing ON customer_subscriptions(next_billing_date);
CREATE INDEX IF NOT EXISTS idx_invoices_tenant_status ON invoices(tenant_id, status);
CREATE INDEX IF NOT EXISTS idx_invoices_due_date ON invoices(due_date);
CREATE INDEX IF NOT EXISTS idx_payments_invoice_status ON payments(invoice_id, status);
CREATE INDEX IF NOT EXISTS idx_notifications_status_created ON notifications(status, created_at);
CREATE INDEX IF NOT EXISTS idx_audit_logs_tenant_created ON audit_logs(tenant_id, created_at);
CREATE UNIQUE INDEX IF NOT EXISTS uq_payments_one_success_per_invoice
    ON payments(invoice_id)
    WHERE status = 'SUCCEEDED';

COMMIT;
