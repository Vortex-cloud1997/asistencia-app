-- Solo pruebas: segunda empresa con un código de empleado repetido (0142) y su propia tablet.
-- PIN 1234 (mismo hash que el demo). Llave de la tablet: beta-llave-tablet-pruebas

INSERT INTO company (code, name) VALUES ('beta', 'Empresa beta');

INSERT INTO empleado (company_id, codigo, nombre, cargo, pin_hash, activo)
SELECT c.id, '0142', 'Bruno Beta', 'Operario', e.pin_hash, true
FROM company c, empleado e
WHERE c.code = 'beta' AND e.codigo = '0142'
  AND e.company_id = (SELECT id FROM company WHERE code = 'demo');

INSERT INTO equipo (company_id, nombre, huella_llave)
SELECT id, 'Tablet beta', 'a78321394be5fec9d4cd3898df68e8b2c2ff87da09da774a47f32e5a5ca6314b'
FROM company WHERE code = 'beta';

-- Empleados 0901..0910 de demo, uno por prueba de sesión (PIN 1234)
INSERT INTO empleado (company_id, codigo, nombre, cargo, pin_hash, activo)
SELECT c.id, '09' || lpad(g::text, 2, '0'), 'Prueba ' || g, 'Pruebas', e.pin_hash, true
FROM company c
JOIN empleado e ON e.company_id = c.id AND e.codigo = '0142'
CROSS JOIN generate_series(1, 10) AS g
WHERE c.code = 'demo';
