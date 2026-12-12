-- Modo de marcación por empresa: TABLET (la tablet de la entrada valida el QR del celular) o
-- DESK (la PC muestra el QR y el celular lo escanea con ubicación). Las empresas existentes quedan en TABLET.
ALTER TABLE company ADD COLUMN punch_mode VARCHAR(10) NOT NULL DEFAULT 'TABLET'
    CONSTRAINT ck_company_punch_mode CHECK (punch_mode IN ('TABLET', 'DESK'));

-- Ubicación de la oficina (solo modo escritorio): latitud, longitud y radio permitido en metros
ALTER TABLE company ADD COLUMN office_lat      NUMERIC(9, 6) CHECK (office_lat BETWEEN -90 AND 90);
ALTER TABLE company ADD COLUMN office_lng      NUMERIC(9, 6) CHECK (office_lng BETWEEN -180 AND 180);
ALTER TABLE company ADD COLUMN office_radius_m INTEGER       CHECK (office_radius_m BETWEEN 1 AND 50000);

-- En el modo escritorio la ubicación es obligatoria; en el modo tablet no se guarda
ALTER TABLE company ADD CONSTRAINT ck_company_ubicacion CHECK (
    (punch_mode = 'DESK'   AND office_lat IS NOT NULL AND office_lng IS NOT NULL AND office_radius_m IS NOT NULL)
 OR (punch_mode = 'TABLET' AND office_lat IS NULL     AND office_lng IS NULL     AND office_radius_m IS NULL));
