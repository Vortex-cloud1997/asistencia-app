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
