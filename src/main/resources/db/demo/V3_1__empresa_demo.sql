-- Empresa de demostración y asignación de los datos demo existentes

INSERT INTO company (code, name) VALUES ('demo', 'Empresa demo');

UPDATE empleado  SET company_id = (SELECT id FROM company WHERE code = 'demo') WHERE company_id IS NULL;
UPDATE equipo    SET company_id = (SELECT id FROM company WHERE code = 'demo') WHERE company_id IS NULL;
UPDATE token_qr  SET company_id = (SELECT id FROM company WHERE code = 'demo') WHERE company_id IS NULL;
UPDATE marcacion SET company_id = (SELECT id FROM company WHERE code = 'demo') WHERE company_id IS NULL;
