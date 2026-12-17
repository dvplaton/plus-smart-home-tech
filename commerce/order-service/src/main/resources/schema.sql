-- Hibernate (ddl-auto: update) не обновляет CHECK-ограничение enum-колонки в уже созданной таблице,
-- поэтому без этой строки статус PENDING_CONFIRMATION не сохранится в существующей БД.
ALTER TABLE IF EXISTS orders DROP CONSTRAINT IF EXISTS orders_status_check;
