UPDATE customers
SET (first_name, last_name) = (SELECT first_name, last_name FROM split_customer_name(full_name))
WHERE first_name IS NULL OR last_name IS NULL;

ALTER TABLE customers
    ALTER COLUMN first_name SET NOT NULL,
    ALTER COLUMN last_name SET NOT NULL,
    ADD CONSTRAINT customers_name_parts_key
        UNIQUE NULLS NOT DISTINCT (first_name, last_name, address, phone);
