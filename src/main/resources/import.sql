-- Datos de PRUEBA para desarrollo. Todos los PIN son 1234.
-- Se carga solo con schema-management drop-and-create (perfil dev).

INSERT INTO empleado (codigo, nombre, cargo, pin_hash, activo) VALUES ('0142', 'María Fernanda López', 'Asistente contable', '$2a$10$KmHvoTimYkMA75VM5aMqv.D5/aZrjvmK22RZFtCpulkhT6gHCXo2W', true);
INSERT INTO empleado (codigo, nombre, cargo, pin_hash, activo) VALUES ('0107', 'Carlos Andrade', 'Bodeguero', '$2a$10$CrlUOzGLf0T1LFNEwG1qHeo9UFsBsFOclHNvDV9j97iOVebagBfEq', true);
INSERT INTO empleado (codigo, nombre, cargo, pin_hash, activo) VALUES ('0115', 'Lucía Paredes', 'Recepcionista', '$2a$10$.mSKvMTanCo/44KLDVndNehWcxlZWuEKaiXELkE5ClBZqem1hCv6K', true);
INSERT INTO empleado (codigo, nombre, cargo, pin_hash, activo) VALUES ('0121', 'Jorge Mendoza', 'Vendedor', '$2a$10$M6iXJ1IA1Hj6rPcFbsgyve73uDdwYCYV5iITVzir2WnL023OkD4lW', true);
INSERT INTO empleado (codigo, nombre, cargo, pin_hash, activo) VALUES ('0133', 'Andrés Villacís', 'Chofer', '$2a$10$JQGr5t8eueBuogBFx2H8gOEj9J/t/KXmzYkOyyrZsjWTisxPTtM6S', true);
INSERT INTO empleado (codigo, nombre, cargo, pin_hash, activo) VALUES ('0150', 'Paola Guerrero', 'Cajera', '$2a$10$uWLLtIu.RTc1c9odWNtm/uTIeHuysTB8vI1Mui3vH5E3SvxChuG12', true);

-- Llave de la tablet de prueba: demo-llave-tablet-cambiar-en-produccion
-- (en la base solo va su huella SHA-256)
INSERT INTO equipo (nombre, huella_llave) VALUES ('Tablet entrada principal', 'bcff52484d7b14744d4f7803a54c7a5972001cfc7eb3718bddc7ad9304ebe693');
