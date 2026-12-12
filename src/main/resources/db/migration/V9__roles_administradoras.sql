-- Roles del panel: ADMIN (todo), SUPPORT (lectura y PIN) y READER (solo lectura).
-- Las administradoras existentes se quedan como ADMIN. La restricción de V7 no tenía nombre propio:
-- PostgreSQL la llamó administrator_role_check.
ALTER TABLE administrator DROP CONSTRAINT administrator_role_check;
ALTER TABLE administrator ADD CONSTRAINT ck_administrator_role CHECK (role IN ('ADMIN', 'SUPPORT', 'READER'));

-- Para contar las ADMIN activas de una empresa (siempre debe quedar una)
CREATE INDEX ix_administrator_empresa_rol ON administrator (company_id, role) WHERE active;
