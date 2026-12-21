-- V1.2: semillas de las pruebas automáticas (solo %test). Necesitan la empresa demo (V1.1). Todos los PIN son 1234.

-- Empresa beta: repite el código 0142 de demo y tiene su propia tablet, para probar el aislamiento
INSERT INTO company (code, name) VALUES ('beta', 'Empresa beta');

INSERT INTO office_site (company_id, nombre, principal)
SELECT id, 'Oficina principal', TRUE FROM company WHERE code = 'beta';

INSERT INTO empleado (company_id, site_id, codigo, nombre, cargo, pin_hash, activo, punch_mode)
SELECT s.company_id, s.id, '0142', 'Bruno Beta', 'Operario', e.pin_hash, TRUE, 'TABLET'
FROM office_site s
JOIN company beta ON beta.id = s.company_id AND beta.code = 'beta'
JOIN company demo ON demo.code = 'demo'
JOIN empleado e   ON e.company_id = demo.id AND e.codigo = '0142'
WHERE s.principal;

-- Llave de la tablet: beta-llave-tablet-pruebas
INSERT INTO equipo (company_id, site_id, nombre, huella_llave)
SELECT s.company_id, s.id, 'Tablet beta', 'a78321394be5fec9d4cd3898df68e8b2c2ff87da09da774a47f32e5a5ca6314b'
FROM office_site s
JOIN company c ON c.id = s.company_id
WHERE c.code = 'beta' AND s.principal;

-- Empleados de demo, uno por prueba para que no se estorben: 0901..0910 (sesiones) y 0911..0914 (alternancia)
INSERT INTO empleado (company_id, site_id, codigo, nombre, cargo, pin_hash, activo, punch_mode)
SELECT e.company_id, e.site_id, '09' || lpad(g::text, 2, '0'), 'Prueba ' || g, 'Pruebas', e.pin_hash, TRUE, 'TABLET'
FROM empleado e
JOIN company c ON c.id = e.company_id
CROSS JOIN generate_series(1, 14) AS g
WHERE c.code = 'demo' AND e.codigo = '0142'
ORDER BY g;

-- Todos los que aún no tienen período laboral ingresan hoy (en la zona de la app)
INSERT INTO employment_period (company_id, employee_id, desde, creado_en)
SELECT e.company_id, e.id, (now() AT TIME ZONE 'America/Guayaquil')::date, now()
FROM empleado e
WHERE NOT EXISTS (SELECT 1 FROM employment_period p WHERE p.employee_id = e.id)
ORDER BY e.id;
