-- Una tablet perdida o reemplazada se desactiva; nunca se borra (sus marcaciones la referencian)
ALTER TABLE equipo ADD COLUMN activo BOOLEAN NOT NULL DEFAULT TRUE;
