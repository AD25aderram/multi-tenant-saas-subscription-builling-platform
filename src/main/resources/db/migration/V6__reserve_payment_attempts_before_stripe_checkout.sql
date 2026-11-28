ALTER TABLE payments
    ALTER COLUMN stripe_checkout_session_id DROP NOT NULL,
    ALTER COLUMN expires_at DROP NOT NULL;
