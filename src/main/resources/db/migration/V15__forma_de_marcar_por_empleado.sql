-- Cada empleado marca de UNA forma: TABLET (muestra su QR a la tablet de su sede) o DESK (escanea el QR de
-- su PC con su celular). Una empresa puede mezclar las dos (p. ej. el 10 % sin PC marca con tablet).
-- company.punch_mode pasa a ser la forma por defecto para empleados nuevos.
-- Los empleados existentes quedan con la forma actual de su empresa.
ALTER TABLE empleado ADD COLUMN punch_mode VARCHAR(10);
UPDATE empleado e SET punch_mode = c.punch_mode FROM company c WHERE c.id = e.company_id;
ALTER TABLE empleado
    ALTER COLUMN punch_mode SET NOT NULL,
    ADD CONSTRAINT ck_empleado_punch_mode CHECK (punch_mode IN ('TABLET', 'DESK'));
