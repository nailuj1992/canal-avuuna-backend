-- Titulos y descripciones de relatos y libros en otros idiomas (el español sigue siendo el original y no se toca: la
-- traduccion referencia el relato o libro por UUID, sin FK entre esquemas). Aditiva: la version anterior del back no
-- lee ni escribe estas tablas.

-- Una fila por relato o libro e idioma: la propuesta en revision (de la IA o escrita a mano) y lo publicado, cada uno
-- con el original español del que deriva (para saber si el original cambio despues). La IA solo escribe la propuesta;
-- publicar es siempre una accion del administrador. lock_version: bloqueo optimista (dos administradores no se pisan).
CREATE TABLE adaptation.metadata_adaptation (
    id                           UUID           PRIMARY KEY,
    entity_type                  VARCHAR(10)    NOT NULL,
    entity_id                    UUID           NOT NULL, -- no cross-schema FK (stories.story / stories.book)
    target_locale                VARCHAR(10)    NOT NULL,
    proposed_source_title        VARCHAR(150),
    proposed_source_description  VARCHAR(1000),
    proposed_title               VARCHAR(150),
    proposed_description         VARCHAR(1000),
    proposed_origin              VARCHAR(10),
    proposed_at                  TIMESTAMPTZ,
    published_source_title       VARCHAR(150),
    published_source_description VARCHAR(1000),
    published_title              VARCHAR(150),
    published_description        VARCHAR(1000),
    published_at                 TIMESTAMPTZ,
    lock_version                 INTEGER        NOT NULL DEFAULT 0,
    created_at                   TIMESTAMPTZ    NOT NULL,
    updated_at                   TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uq_metadata_adaptation UNIQUE (entity_type, entity_id, target_locale),
    CONSTRAINT ck_metadata_entity_type CHECK (entity_type IN ('STORY', 'BOOK')),
    CONSTRAINT ck_metadata_origin CHECK (proposed_origin IS NULL OR proposed_origin IN ('AI', 'MANUAL'))
);

-- Cada llamada a la IA para un titulo: modelo, tokens y coste estimado (como adaptation.generation para capitulos).
-- Cuentan para el limite diario de generaciones.
CREATE TABLE adaptation.metadata_generation (
    id                      UUID           PRIMARY KEY,
    metadata_adaptation_id  UUID           NOT NULL REFERENCES adaptation.metadata_adaptation (id) ON DELETE CASCADE,
    provider                VARCHAR(40)    NOT NULL,
    model                   VARCHAR(80)    NOT NULL,
    prompt_version          VARCHAR(20)    NOT NULL,
    status                  VARCHAR(12)    NOT NULL,
    attempts                INTEGER        NOT NULL DEFAULT 0,
    input_tokens            INTEGER        NOT NULL DEFAULT 0,
    output_tokens           INTEGER        NOT NULL DEFAULT 0,
    estimated_cost          NUMERIC(12, 6) NOT NULL DEFAULT 0,
    error_message           VARCHAR(500),
    created_at              TIMESTAMPTZ    NOT NULL,
    CONSTRAINT ck_metadata_generation_status CHECK (status IN ('SUCCEEDED', 'FAILED'))
);

CREATE INDEX ix_metadata_generation_adaptation ON adaptation.metadata_generation (metadata_adaptation_id, created_at DESC);
CREATE INDEX ix_metadata_generation_created ON adaptation.metadata_generation (created_at);
