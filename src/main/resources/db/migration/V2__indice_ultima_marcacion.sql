-- Consulta de la última marcación por empleado
CREATE INDEX ix_marcacion_empleado_fecha ON marcacion (empleado_id, fecha_hora DESC);
