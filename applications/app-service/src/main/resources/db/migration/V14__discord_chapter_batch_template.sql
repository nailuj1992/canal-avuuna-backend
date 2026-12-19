-- Plantilla para anunciar en un solo mensaje varios capitulos del mismo libro que salen a la vez (CHAPTER_BATCH).
-- Solo amplia los tipos admitidos: el codigo anterior nunca escribe ni lee ese tipo.
ALTER TABLE discord.message_template DROP CONSTRAINT message_template_kind_check;
ALTER TABLE discord.message_template ADD CONSTRAINT message_template_kind_check
    CHECK (kind IN ('CHAPTER', 'CHAPTER_BATCH', 'VIDEO', 'SHORT', 'PREMIERE', 'LIVE'));

-- Menciona a quien ya mencionaba el aviso de un capitulo (p. ej. el rol de lectores), con el texto por defecto.
INSERT INTO discord.message_template (kind, text, mention, role_id, updated_at)
SELECT 'CHAPTER_BATCH', NULL, mention, role_id, now() FROM discord.message_template WHERE kind = 'CHAPTER'
ON CONFLICT (kind) DO NOTHING;
