-- Выполняется после перевода всех экземпляров приложения на новые поля.
DROP TRIGGER sync_customer_names ON customers;
DROP FUNCTION sync_customer_names();
ALTER TABLE customers DROP COLUMN full_name;
