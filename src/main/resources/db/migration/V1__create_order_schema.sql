-- Initial order schema. Hibernate runs in ddl-auto=validate mode, so column types must match the entities.
CREATE TABLE orders (
    id                       BIGSERIAL      PRIMARY KEY,
    checkout_id              VARCHAR(100)   NOT NULL,
    user_id                  VARCHAR(100)   NOT NULL,
    customer_name            VARCHAR(255)   NOT NULL,
    customer_email           VARCHAR(255)   NOT NULL,
    customer_phone           VARCHAR(30),
    shipping_street          VARCHAR(255)   NOT NULL,
    shipping_city            VARCHAR(100)   NOT NULL,
    shipping_state           VARCHAR(100),
    shipping_postal_code     VARCHAR(20)    NOT NULL,
    shipping_country         VARCHAR(2)     NOT NULL,
    total_amount             NUMERIC(19, 2) NOT NULL CHECK (total_amount >= 0),
    order_status             VARCHAR(32)    NOT NULL CHECK (order_status IN ('PENDING_PAYMENT', 'CONFIRMED', 'CANCELLED')),
    payment_status           VARCHAR(32)    NOT NULL CHECK (payment_status IN ('PENDING', 'SUCCEEDED', 'FAILED')),
    inventory_reservation_id VARCHAR(100),
    created_at               TIMESTAMPTZ    NOT NULL,
    updated_at               TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uk_orders_checkout_id UNIQUE (checkout_id)
);

CREATE INDEX idx_orders_user_id ON orders (user_id);

CREATE TABLE order_items (
    id           BIGSERIAL      PRIMARY KEY,
    order_id     BIGINT         NOT NULL REFERENCES orders (id),
    product_id   VARCHAR(100)   NOT NULL,
    product_name VARCHAR(255)   NOT NULL,
    quantity     INTEGER        NOT NULL CHECK (quantity > 0),
    unit_price   NUMERIC(19, 2) NOT NULL CHECK (unit_price >= 0),
    subtotal     NUMERIC(19, 2) NOT NULL CHECK (subtotal = unit_price * quantity)
);

CREATE INDEX idx_order_items_order_id ON order_items (order_id);
