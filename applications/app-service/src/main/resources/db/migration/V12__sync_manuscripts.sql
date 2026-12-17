-- Sincronizacion de un documento maestro (DOCX) con los relatos. Aditiva: la version anterior del back no usa nada de
-- esto (las columnas nuevas tienen valor por defecto y los triggers solo suben un contador).

-- 1) Revision de la estructura de cada relato. Sube con cada cambio de sus libros y capitulos (crear, borrar, renombrar,
--    editar, reordenar, publicar), venga de donde venga (panel, sincronizacion, consola). La sincronizacion la anota al
--    analizar y, al aplicar, bloquea la fila del relato y comprueba que no cambio: nunca se aplica sobre una estructura
--    vieja. Marcar un capitulo como anunciado no cuenta (no es un cambio editorial).
ALTER TABLE stories.story ADD COLUMN revision BIGINT NOT NULL DEFAULT 0;

CREATE OR REPLACE FUNCTION stories.bump_story_revision(target UUID) RETURNS VOID AS $$
BEGIN
    IF target IS NOT NULL THEN
        UPDATE stories.story SET revision = revision + 1 WHERE id = target;
    END IF;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION stories.book_revision_trigger() RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP IN ('UPDATE', 'DELETE') THEN
        PERFORM stories.bump_story_revision(OLD.story_id);
    END IF;
    IF TG_OP IN ('INSERT', 'UPDATE') AND (TG_OP = 'INSERT' OR NEW.story_id IS DISTINCT FROM OLD.story_id) THEN
        PERFORM stories.bump_story_revision(NEW.story_id);
    END IF;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER book_revision
    AFTER INSERT OR DELETE OR UPDATE OF story_id, kind, title, slug, position ON stories.book
    FOR EACH ROW EXECUTE FUNCTION stories.book_revision_trigger();

CREATE OR REPLACE FUNCTION stories.chapter_revision_trigger() RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP IN ('UPDATE', 'DELETE') THEN
        PERFORM stories.bump_story_revision((SELECT story_id FROM stories.book WHERE id = OLD.book_id));
    END IF;
    IF TG_OP = 'INSERT' OR (TG_OP = 'UPDATE' AND NEW.book_id IS DISTINCT FROM OLD.book_id) THEN
        PERFORM stories.bump_story_revision((SELECT story_id FROM stories.book WHERE id = NEW.book_id));
    END IF;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER chapter_revision
    AFTER INSERT OR DELETE OR UPDATE OF book_id, title, slug, content, position, publish_at, version ON stories.chapter
    FOR EACH ROW EXECUTE FUNCTION stories.chapter_revision_trigger();

-- 2) Huella de las imagenes subidas: la sincronizacion reutiliza una imagen ya subida (misma huella) en vez de
--    duplicarla. Las anteriores a esta migracion no tienen huella (NULL).
ALTER TABLE stories.image ADD COLUMN sha256 VARCHAR(64);
CREATE INDEX ix_image_sha256 ON stories.image (sha256) WHERE sha256 IS NOT NULL;

-- 3) Sesiones de sincronizacion: lo que el navegador extrajo del documento (por partes), las imagenes pendientes, el
--    analisis y las decisiones del administrador. Datos temporales: se purgan al caducar (las imagenes y los bloques);
--    del resultado queda el informe. No entran en los respaldos.
CREATE SCHEMA IF NOT EXISTS sync;

CREATE TABLE sync.session (
    id                  UUID          PRIMARY KEY,
    -- Sin FK (un esquema por modulo): si el relato se borra, aplicar falla (no existe) y la sesion caduca sola.
    story_id            UUID,
    new_story_title     VARCHAR(150),
    source_name         VARCHAR(255)  NOT NULL,
    source_kind         VARCHAR(10)   NOT NULL,
    source_size         BIGINT        NOT NULL,
    source_sha256       CHAR(64)      NOT NULL,
    extractor_version   VARCHAR(40)   NOT NULL,
    status              VARCHAR(20)   NOT NULL,
    block_count         INTEGER       NOT NULL DEFAULT 0,
    text_length         BIGINT        NOT NULL DEFAULT 0,
    next_chunk          INTEGER       NOT NULL DEFAULT 0,
    image_count         INTEGER       NOT NULL DEFAULT 0,
    image_bytes         BIGINT        NOT NULL DEFAULT 0,
    base_revision       BIGINT,
    overrides           TEXT,
    decisions           TEXT,
    analysis            TEXT,
    report              TEXT,
    created_at          TIMESTAMPTZ   NOT NULL,
    updated_at          TIMESTAMPTZ   NOT NULL,
    expires_at          TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_session_target CHECK (story_id IS NOT NULL OR new_story_title IS NOT NULL)
);

CREATE INDEX ix_session_expires ON sync.session (expires_at);

CREATE TABLE sync.block_chunk (
    session_id   UUID     NOT NULL REFERENCES sync.session (id) ON DELETE CASCADE,
    seq          INTEGER  NOT NULL,
    block_count  INTEGER  NOT NULL,
    payload      TEXT     NOT NULL,
    PRIMARY KEY (session_id, seq)
);

CREATE TABLE sync.image (
    session_id    UUID         NOT NULL REFERENCES sync.session (id) ON DELETE CASCADE,
    sha256        CHAR(64)     NOT NULL,
    content_type  VARCHAR(40)  NOT NULL,
    size_bytes    INTEGER      NOT NULL,
    data          BYTEA        NOT NULL,
    PRIMARY KEY (session_id, sha256)
);

-- El texto ya convertido de cada capitulo detectado (para la vista previa y para aplicar).
CREATE TABLE sync.chapter_draft (
    session_id   UUID          NOT NULL REFERENCES sync.session (id) ON DELETE CASCADE,
    draft_key    VARCHAR(40)   NOT NULL,
    title        VARCHAR(150)  NOT NULL,
    word_count   INTEGER       NOT NULL,
    content      TEXT          NOT NULL,
    plain_text   TEXT          NOT NULL,
    content_hash CHAR(64)      NOT NULL,
    images       TEXT          NOT NULL,
    PRIMARY KEY (session_id, draft_key)
);
