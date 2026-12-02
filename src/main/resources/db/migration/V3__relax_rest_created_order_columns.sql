-- Orders created through the REST API carry only customerId and items. Customer contact details,
-- the shipping address and product names are therefore optional at the database level.
-- Orders that arrive from the order.requested event still have them populated by the Kafka listener.
ALTER TABLE orders ALTER COLUMN customer_name DROP NOT NULL;
ALTER TABLE orders ALTER COLUMN customer_email DROP NOT NULL;
ALTER TABLE orders ALTER COLUMN shipping_street DROP NOT NULL;
ALTER TABLE orders ALTER COLUMN shipping_city DROP NOT NULL;
ALTER TABLE orders ALTER COLUMN shipping_postal_code DROP NOT NULL;
ALTER TABLE orders ALTER COLUMN shipping_country DROP NOT NULL;

ALTER TABLE order_items ALTER COLUMN product_name DROP NOT NULL;
