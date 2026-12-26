-- Which provider took the money: a refund must go back the same way. Everything so far was Stripe.
ALTER TABLE payments ADD COLUMN provider VARCHAR(255) DEFAULT 'STRIPE' NOT NULL;
ALTER TABLE payments ADD CONSTRAINT payments_provider_check CHECK (provider IN ('STRIPE'));

-- Safe refunds: attempt is part of the idempotency key (refund-<id>-<attempt>) and only grows after a clear
-- "no" from the provider. processing_since is set while the provider's answer is awaited.
ALTER TABLE refund_requests ADD COLUMN provider_refund_id VARCHAR(255);
ALTER TABLE refund_requests ADD COLUMN processing_since TIMESTAMP(6) WITHOUT TIME ZONE;
ALTER TABLE refund_requests ADD COLUMN attempt INTEGER DEFAULT 1 NOT NULL;
