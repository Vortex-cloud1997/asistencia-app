-- Sesiones por canal: MOBILE (el celular) y DESK (la web de la PC, modo escritorio).
-- Una sola sesión activa por empleado y por canal: entrar en la PC no cierra la del celular.
-- Las sesiones existentes son del celular.
ALTER TABLE employee_session ADD COLUMN channel VARCHAR(10) NOT NULL DEFAULT 'MOBILE'
    CONSTRAINT ck_employee_session_channel CHECK (channel IN ('MOBILE', 'DESK'));

DROP INDEX ux_session_activa;
CREATE UNIQUE INDEX ux_session_activa ON employee_session (employee_id, channel) WHERE revoked_at IS NULL;
