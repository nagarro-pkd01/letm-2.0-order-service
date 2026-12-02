-- Order lifecycle: PENDING -> PAYMENT_PENDING -> CONFIRMED | CANCELLED, with a cancellation reason.
-- Existing rows are migrated: PENDING_PAYMENT becomes PAYMENT_PENDING, and CANCELLED rows came from payment failure.

ALTER TABLE orders RENAME COLUMN user_id TO customer_id;
DROP INDEX idx_orders_user_id;

UPDATE orders SET order_status = 'PAYMENT_PENDING' WHERE order_status = 'PENDING_PAYMENT';
ALTER TABLE orders DROP CONSTRAINT orders_order_status_check;
ALTER TABLE orders ADD CONSTRAINT ck_orders_order_status
    CHECK (order_status IN ('PENDING', 'PAYMENT_PENDING', 'CONFIRMED', 'CANCELLED'));

ALTER TABLE orders ADD COLUMN cancellation_reason VARCHAR(32);
UPDATE orders SET cancellation_reason = 'PAYMENT_FAILED' WHERE order_status = 'CANCELLED';
ALTER TABLE orders ADD CONSTRAINT ck_orders_cancellation_reason
    CHECK (cancellation_reason IN ('OUT_OF_STOCK', 'INVENTORY_UNAVAILABLE', 'PAYMENT_FAILED', 'PAYMENT_TIMEOUT', 'CUSTOMER_CANCELLED'));
ALTER TABLE orders ADD CONSTRAINT ck_orders_cancellation_matches_status
    CHECK ((order_status = 'CANCELLED') = (cancellation_reason IS NOT NULL));

ALTER TABLE orders ADD COLUMN inventory_first_attempt_at TIMESTAMPTZ;
ALTER TABLE orders ADD COLUMN payment_requested_at TIMESTAMPTZ;

CREATE INDEX idx_orders_customer_created ON orders (customer_id, created_at);
CREATE INDEX idx_orders_status_created ON orders (order_status, created_at);
CREATE INDEX idx_orders_created_at ON orders (created_at);
