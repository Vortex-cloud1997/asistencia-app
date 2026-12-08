-- Pertenencia obligatoria a una empresa y restricciones que impiden relaciones entre empresas.
-- Falla si alguna fila quedó sin empresa: nunca se asigna una por defecto.

ALTER TABLE empleado  ALTER COLUMN company_id SET NOT NULL;
ALTER TABLE equipo    ALTER COLUMN company_id SET NOT NULL;
ALTER TABLE token_qr  ALTER COLUMN company_id SET NOT NULL;
ALTER TABLE marcacion ALTER COLUMN company_id SET NOT NULL;

-- El código de empleado es único dentro de cada empresa
ALTER TABLE empleado DROP CONSTRAINT empleado_codigo_key;
ALTER TABLE empleado ADD CONSTRAINT uq_empleado_empresa_codigo UNIQUE (company_id, codigo);

-- Necesarias para las llaves foráneas compuestas
ALTER TABLE empleado ADD CONSTRAINT uq_empleado_id_empresa UNIQUE (id, company_id);
ALTER TABLE equipo   ADD CONSTRAINT uq_equipo_id_empresa   UNIQUE (id, company_id);

ALTER TABLE marcacion
    DROP CONSTRAINT fk_marcacion_empleado,
    DROP CONSTRAINT fk_marcacion_equipo,
    ADD CONSTRAINT fk_marcacion_empleado FOREIGN KEY (empleado_id, company_id) REFERENCES empleado (id, company_id),
    ADD CONSTRAINT fk_marcacion_equipo   FOREIGN KEY (equipo_id, company_id)   REFERENCES equipo (id, company_id);

ALTER TABLE token_qr
    DROP CONSTRAINT fk_token_qr_empleado,
    ADD CONSTRAINT fk_token_qr_empleado FOREIGN KEY (empleado_id, company_id) REFERENCES empleado (id, company_id);

CREATE INDEX ix_marcacion_empresa_fecha ON marcacion (company_id, fecha_hora);
