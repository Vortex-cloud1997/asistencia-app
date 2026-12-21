-- V1.1: empresa de DEMOSTRACIÓN. Solo %dev y %test: nunca se aplica en el lab ni en PROD.

INSERT INTO company (code, name) VALUES ('demo', 'Empresa demo');

INSERT INTO office_site (company_id, nombre, principal)
SELECT id, 'Oficina principal', TRUE FROM company WHERE code = 'demo';

-- Todos los PIN son 1234
INSERT INTO empleado (company_id, site_id, codigo, nombre, cargo, pin_hash, activo, punch_mode)
SELECT s.company_id, s.id, d.codigo, d.nombre, d.cargo, d.pin_hash, TRUE, 'TABLET'
FROM (VALUES
    (1, '0142', 'María Fernanda López', 'Asistente contable', '$2a$10$KmHvoTimYkMA75VM5aMqv.D5/aZrjvmK22RZFtCpulkhT6gHCXo2W'),
    (2, '0107', 'Carlos Andrade',       'Bodeguero',          '$2a$10$CrlUOzGLf0T1LFNEwG1qHeo9UFsBsFOclHNvDV9j97iOVebagBfEq'),
    (3, '0115', 'Lucía Paredes',        'Recepcionista',      '$2a$10$.mSKvMTanCo/44KLDVndNehWcxlZWuEKaiXELkE5ClBZqem1hCv6K'),
    (4, '0121', 'Jorge Mendoza',        'Vendedor',           '$2a$10$M6iXJ1IA1Hj6rPcFbsgyve73uDdwYCYV5iITVzir2WnL023OkD4lW'),
    (5, '0133', 'Andrés Villacís',      'Chofer',             '$2a$10$JQGr5t8eueBuogBFx2H8gOEj9J/t/KXmzYkOyyrZsjWTisxPTtM6S'),
    (6, '0150', 'Paola Guerrero',       'Cajera',             '$2a$10$uWLLtIu.RTc1c9odWNtm/uTIeHuysTB8vI1Mui3vH5E3SvxChuG12')
) AS d (orden, codigo, nombre, cargo, pin_hash)
JOIN company c ON c.code = 'demo'
JOIN office_site s ON s.company_id = c.id AND s.principal
ORDER BY d.orden;

-- Ingresan hoy (en la zona de la app, no en la del servidor): así no nacen con ausencias inventadas
INSERT INTO employment_period (company_id, employee_id, desde, creado_en)
SELECT e.company_id, e.id, (now() AT TIME ZONE 'America/Guayaquil')::date, now()
FROM empleado e
JOIN company c ON c.id = e.company_id
WHERE c.code = 'demo'
ORDER BY e.id;

-- Llave de la tablet de prueba: demo-llave-tablet-cambiar-en-produccion (en la base solo va su huella SHA-256)
INSERT INTO equipo (company_id, site_id, nombre, huella_llave)
SELECT s.company_id, s.id, 'Tablet entrada principal', 'bcff52484d7b14744d4f7803a54c7a5972001cfc7eb3718bddc7ad9304ebe693'
FROM office_site s
JOIN company c ON c.id = s.company_id
WHERE c.code = 'demo' AND s.principal;
