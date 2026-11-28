UPDATE customer_subscriptions s
SET status = 'ACTIVE'
WHERE s.status IN ('PENDING', 'PAST_DUE')
  AND EXISTS (
      SELECT 1
      FROM invoices i
      WHERE i.tenant_id = s.tenant_id
        AND i.subscription_id = s.id
        AND i.status = 'PAID'
  )
  AND NOT EXISTS (
      SELECT 1
      FROM invoices i
      WHERE i.tenant_id = s.tenant_id
        AND i.subscription_id = s.id
        AND i.status IN ('OPEN', 'OVERDUE')
  );
