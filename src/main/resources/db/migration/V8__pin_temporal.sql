-- PIN temporal: lo genera el panel al dar de alta o restablecer; el empleado debe cambiarlo en su primer ingreso.
-- Los empleados existentes conservan su PIN actual.
ALTER TABLE empleado ADD COLUMN pin_temporal BOOLEAN NOT NULL DEFAULT FALSE;
