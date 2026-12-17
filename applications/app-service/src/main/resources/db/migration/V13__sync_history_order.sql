-- Historial y reorganizacion de la sincronizacion. Aditiva: la version anterior del back no lee ni escribe nada de esto
-- (la columna nueva tiene valor por defecto).

-- 1) El administrador acepto aplicar el orden del documento. Por defecto no: nunca se reorganiza sin pedirlo.
ALTER TABLE sync.session ADD COLUMN apply_order BOOLEAN NOT NULL DEFAULT FALSE;

-- 2) Historial de un relato: sus sincronizaciones aplicadas, de la mas reciente a la mas antigua.
CREATE INDEX ix_session_story_applied ON sync.session (story_id, updated_at DESC) WHERE status = 'APPLIED';
