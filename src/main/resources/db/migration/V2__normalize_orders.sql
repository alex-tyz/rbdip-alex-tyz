CREATE TABLE customers (
    id BIGSERIAL PRIMARY KEY,
    full_name VARCHAR(255) NOT NULL,
    address VARCHAR(500),
    phone VARCHAR(50),
    CONSTRAINT customers_contact_key UNIQUE NULLS NOT DISTINCT (full_name, address, phone)
);

ALTER TABLE orders ADD COLUMN customer_id BIGINT;
ALTER TABLE order_items ADD COLUMN product_id BIGINT;

INSERT INTO customers (full_name, address, phone)
SELECT DISTINCT customer_full_name, customer_address, customer_phone
FROM orders;

UPDATE orders AS o
SET customer_id = c.id
FROM customers AS c
WHERE c.full_name = o.customer_full_name
  AND c.address IS NOT DISTINCT FROM o.customer_address
  AND c.phone IS NOT DISTINCT FROM o.customer_phone;

-- В V1 нет идентификатора товара. Переносим только однозначные совпадения.
WITH unique_products AS (
    SELECT name, price, MIN(id) AS id
    FROM products
    GROUP BY name, price
    HAVING COUNT(*) = 1
)
UPDATE order_items AS oi
SET product_id = p.id
FROM unique_products AS p
WHERE p.name = oi.product_name AND p.price = oi.product_price;

DO $$
DECLARE
    unresolved_item_id BIGINT;
BEGIN
    SELECT id INTO unresolved_item_id
    FROM order_items
    WHERE product_id IS NULL
    LIMIT 1;

    IF FOUND THEN
        RAISE EXCEPTION 'Cannot resolve product for order_items.id=%: expected exactly one matching name and price',
            unresolved_item_id;
    END IF;
END $$;

ALTER TABLE orders
    ALTER COLUMN customer_id SET NOT NULL,
    ADD CONSTRAINT orders_customer_fk FOREIGN KEY (customer_id) REFERENCES customers (id),
    DROP COLUMN customer_full_name,
    DROP COLUMN customer_address,
    DROP COLUMN customer_phone;

ALTER TABLE order_items
    ALTER COLUMN product_id SET NOT NULL,
    ADD CONSTRAINT order_items_product_fk FOREIGN KEY (product_id) REFERENCES products (id),
    DROP COLUMN product_name,
    DROP COLUMN product_price;

CREATE INDEX orders_customer_id_idx ON orders (customer_id);
CREATE INDEX order_items_product_id_idx ON order_items (product_id);
