ALTER TABLE customer_subscriptions
    ADD COLUMN scheduled_plan_price_id uuid,
    ADD COLUMN billing_interval varchar(20),
    ADD COLUMN interval_count integer,
    ADD COLUMN billing_anchor_day integer;

UPDATE customer_subscriptions cs
SET billing_interval = p.billing_interval,
    interval_count = p.interval_count,
    billing_anchor_day = EXTRACT(DAY FROM cs.start_date)::integer
FROM plans p
WHERE p.tenant_id = cs.tenant_id
  AND p.id = cs.plan_id;

ALTER TABLE customer_subscriptions
    ALTER COLUMN billing_interval SET NOT NULL,
    ALTER COLUMN interval_count SET NOT NULL,
    ALTER COLUMN billing_anchor_day SET NOT NULL,
    ADD CONSTRAINT fk_subscription_scheduled_plan_price
        FOREIGN KEY (tenant_id, scheduled_plan_price_id, plan_id)
        REFERENCES plan_prices(tenant_id, id, plan_id),
    ADD CONSTRAINT chk_subscription_billing_interval
        CHECK (billing_interval IN ('DAILY', 'WEEKLY', 'MONTHLY', 'YEARLY')),
    ADD CONSTRAINT chk_subscription_interval_count
        CHECK (interval_count > 0),
    ADD CONSTRAINT chk_subscription_billing_anchor_day
        CHECK (billing_anchor_day BETWEEN 1 AND 31);
