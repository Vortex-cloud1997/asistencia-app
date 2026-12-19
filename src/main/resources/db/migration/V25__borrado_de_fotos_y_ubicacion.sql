-- Cumplido el plazo del aviso de privacidad de su empresa, a cada marca se le borran la foto y la ubicación
-- (latitud, longitud, precisión y distancia). La marca se queda: quién, cuándo, ENTRADA/SALIDA, sede, otra sede,
-- teletrabajo y «fuera de zona» (lo que se decidió al marcar).
-- El sello dice CUÁNDO se borraron: sin él, una marca sin coordenadas se leería como «sin ubicación».
ALTER TABLE marcacion ADD COLUMN datos_borrados_en TIMESTAMPTZ(6);

-- Solo las que aún tienen algo por borrar: la tarea diaria las encuentra sin recorrer toda la tabla
CREATE INDEX ix_marcacion_por_borrar ON marcacion (company_id, fecha_hora)
    WHERE datos_borrados_en IS NULL
      AND (foto IS NOT NULL OR latitud IS NOT NULL OR precision_m IS NOT NULL OR distancia_m IS NOT NULL);
