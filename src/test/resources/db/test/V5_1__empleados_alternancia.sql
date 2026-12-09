-- Empleados 0911..0914 de demo para las pruebas de alternancia (PIN 1234)
INSERT INTO empleado (company_id, codigo, nombre, cargo, pin_hash, activo)
SELECT c.id, '09' || lpad(g::text, 2, '0'), 'Prueba ' || g, 'Pruebas', e.pin_hash, true
FROM company c
JOIN empleado e ON e.company_id = c.id AND e.codigo = '0142'
CROSS JOIN generate_series(11, 14) AS g
WHERE c.code = 'demo';
