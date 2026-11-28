CREATE UNIQUE INDEX uq_notifications_payment_link
    ON notifications(payment_id)
    WHERE type = 'PAYMENT_LINK' AND payment_id IS NOT NULL;
