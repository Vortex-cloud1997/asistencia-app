-- Auditoría de todas las acciones del panel y del operador.
-- employee_id: el empleado afectado (si lo hay), para filtrar el historial por persona. Las filas anteriores
-- quedan en null. ADD COLUMN no dispara los triggers de fila: el libro sigue siendo de solo agregar.
ALTER TABLE audit_log ADD COLUMN employee_id BIGINT REFERENCES empleado (id);

-- Filtros del historial (siempre dentro de una empresa y por fecha descendente)
CREATE INDEX ix_auditoria_empleado ON audit_log (company_id, employee_id, creado_en DESC) WHERE employee_id IS NOT NULL;
CREATE INDEX ix_auditoria_accion ON audit_log (company_id, accion, creado_en DESC);
