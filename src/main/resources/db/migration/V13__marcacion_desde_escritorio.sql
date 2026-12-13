-- Modo escritorio: el celular marca sin tablet, con su ubicación.
-- Las marcaciones existentes son de la tablet (valores por defecto).
ALTER TABLE marcacion
    ALTER COLUMN equipo_id DROP NOT NULL,
    ADD COLUMN origen        VARCHAR(10)  NOT NULL DEFAULT 'TABLET'
        CONSTRAINT ck_marcacion_origen CHECK (origen IN ('TABLET', 'DESK')),
    ADD COLUMN latitud       NUMERIC(9,6),
    ADD COLUMN longitud      NUMERIC(9,6),
    ADD COLUMN precision_m   INT CONSTRAINT ck_marcacion_precision CHECK (precision_m >= 0),
    ADD COLUMN distancia_m   INT CONSTRAINT ck_marcacion_distancia CHECK (distancia_m >= 0),
    ADD COLUMN fuera_de_zona BOOLEAN      NOT NULL DEFAULT FALSE,
    -- La de la tablet siempre dice qué tablet la validó
    ADD CONSTRAINT ck_marcacion_equipo CHECK (origen <> 'TABLET' OR equipo_id IS NOT NULL),
    -- Coordenadas completas o ninguna
    ADD CONSTRAINT ck_marcacion_coordenadas CHECK ((latitud IS NULL) = (longitud IS NULL));
