-- V2: buscar rápido la última marcación de cada empleado (regla del intervalo mínimo)
CREATE INDEX ix_marcacion_empleado_fecha ON marcacion (empleado_id, fecha_hora DESC);
