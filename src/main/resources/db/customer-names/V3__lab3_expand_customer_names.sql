ALTER TABLE customers
    ADD COLUMN first_name VARCHAR(255),
    ADD COLUMN last_name VARCHAR(255);

-- Разделяем по первому пробелу после имени. Остаток, включая отчество,
-- сохраняем целиком. Для имени из одного слова фамилия пустая.
CREATE FUNCTION split_customer_name(value TEXT)
RETURNS TABLE (first_name TEXT, last_name TEXT)
LANGUAGE sql IMMUTABLE STRICT AS $$
    SELECT coalesce(parts[1], value), coalesce(parts[2], '')
    FROM regexp_match(value, '^([ ]*[^ ]+) (.+)$') AS parts;
$$;

-- Старый код пишет full_name, новый — first_name и last_name.
CREATE FUNCTION sync_customer_names() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.full_name IS NOT NULL AND (TG_OP = 'INSERT' OR NEW.full_name IS DISTINCT FROM OLD.full_name) THEN
        SELECT first_name, last_name INTO NEW.first_name, NEW.last_name
        FROM split_customer_name(NEW.full_name);
    ELSE
        NEW.full_name := concat_ws(' ', NEW.first_name, NULLIF(NEW.last_name, ''));
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER sync_customer_names
BEFORE INSERT OR UPDATE OF full_name, first_name, last_name ON customers
FOR EACH ROW EXECUTE FUNCTION sync_customer_names();
