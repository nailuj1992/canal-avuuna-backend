-- Adaptaciones linguisticas de los capitulos (traduccion asistida por IA). El español es siempre el original: el
-- capitulo de stories.chapter no se duplica ni se toca; la adaptacion lo referencia por UUID (sin FK entre esquemas).
-- Aditiva: la version anterior del back no lee ni escribe nada de este esquema.
CREATE SCHEMA IF NOT EXISTS adaptation;

-- Una adaptacion por capitulo e idioma de destino. Apunta a su version vigente (aprobada) y a la publicada, que pueden
-- ser distintas (se aprueba y despues se publica, de forma explicita). lock_version: bloqueo optimista de aprobar y
-- publicar (dos administradores no pueden pisarse).
CREATE TABLE adaptation.chapter_adaptation (
    id                     UUID          PRIMARY KEY,
    chapter_id             UUID          NOT NULL, -- no cross-schema FK (stories.chapter)
    target_locale          VARCHAR(10)   NOT NULL,
    current_revision_id    UUID,
    published_revision_id  UUID,
    published_at           TIMESTAMPTZ,
    lock_version           INTEGER       NOT NULL DEFAULT 0,
    created_at             TIMESTAMPTZ   NOT NULL,
    updated_at             TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_adaptation_chapter_locale UNIQUE (chapter_id, target_locale)
);

-- Versiones editoriales: cada propuesta de la IA o borrador manual es una fila nueva; nunca se sobrescribe una version
-- aprobada (el historial permite recuperar cualquiera). source_version es la version del capitulo español de la que
-- deriva; source_title/source_content guardan ese original (para comparar que cambio en español y reutilizar lo ya
-- adaptado de los parrafos que no cambiaron).
CREATE TABLE adaptation.revision (
    id                UUID          PRIMARY KEY,
    adaptation_id     UUID          NOT NULL REFERENCES adaptation.chapter_adaptation (id) ON DELETE CASCADE,
    number            INTEGER       NOT NULL,
    source_version    INTEGER       NOT NULL,
    source_title      VARCHAR(150)  NOT NULL,
    source_content    TEXT          NOT NULL,
    title             VARCHAR(150)  NOT NULL,
    content           TEXT          NOT NULL,
    word_count        INTEGER       NOT NULL,
    origin            VARCHAR(10)   NOT NULL,
    status            VARCHAR(12)   NOT NULL,
    generation_id     UUID,
    base_revision_id  UUID,
    edit_version      INTEGER       NOT NULL DEFAULT 1,
    created_at        TIMESTAMPTZ   NOT NULL,
    updated_at        TIMESTAMPTZ   NOT NULL,
    reviewed_at       TIMESTAMPTZ,
    CONSTRAINT uq_revision_number UNIQUE (adaptation_id, number),
    CONSTRAINT ck_revision_origin CHECK (origin IN ('AI', 'MANUAL')),
    CONSTRAINT ck_revision_status CHECK (status IN ('PROPOSED', 'APPROVED', 'DISCARDED', 'SUPERSEDED'))
);

CREATE INDEX ix_revision_adaptation ON adaptation.revision (adaptation_id, number DESC);

-- Intentos de generacion con IA (no son versiones editoriales): procedencia, consumo y errores.
CREATE TABLE adaptation.generation (
    id                UUID           PRIMARY KEY,
    adaptation_id     UUID           NOT NULL REFERENCES adaptation.chapter_adaptation (id) ON DELETE CASCADE,
    source_version    INTEGER        NOT NULL,
    base_revision_id  UUID,
    reuse_unchanged   BOOLEAN        NOT NULL,
    provider          VARCHAR(40)    NOT NULL,
    model             VARCHAR(80)    NOT NULL,
    prompt_version    VARCHAR(20)    NOT NULL,
    status            VARCHAR(12)    NOT NULL,
    attempts          INTEGER        NOT NULL DEFAULT 0,
    segments_total    INTEGER        NOT NULL DEFAULT 0,
    segments_done     INTEGER        NOT NULL DEFAULT 0,
    segments_reused   INTEGER        NOT NULL DEFAULT 0,
    -- Consumo, para presupuestar la obra: palabras del original procesadas, tokens que informa el proveedor y coste
    -- estimado en USD con los precios configurados (app.adaptation.*-price-per-million). model = el que respondio.
    source_words      INTEGER        NOT NULL DEFAULT 0,
    input_tokens      INTEGER        NOT NULL DEFAULT 0,
    output_tokens     INTEGER        NOT NULL DEFAULT 0,
    estimated_cost    NUMERIC(12, 6) NOT NULL DEFAULT 0,
    revision_id       UUID,
    error_message     VARCHAR(500),
    created_at        TIMESTAMPTZ    NOT NULL,
    started_at        TIMESTAMPTZ,
    completed_at      TIMESTAMPTZ,
    CONSTRAINT ck_generation_status CHECK (status IN ('QUEUED', 'RUNNING', 'SUCCEEDED', 'FAILED'))
);

-- Como mucho una generacion activa por adaptacion: dos peticiones simultaneas no generan (ni cobran) dos veces.
CREATE UNIQUE INDEX uq_generation_active ON adaptation.generation (adaptation_id)
    WHERE status IN ('QUEUED', 'RUNNING');
CREATE INDEX ix_generation_adaptation ON adaptation.generation (adaptation_id, created_at DESC);
-- Limite diario de generaciones (control de costes).
CREATE INDEX ix_generation_created ON adaptation.generation (created_at);

-- Glosario: decisiones terminologicas del proyecto, ampliable desde el panel sin tocar el codigo.
CREATE TABLE adaptation.glossary_term (
    id             UUID          PRIMARY KEY,
    source_locale  VARCHAR(10)   NOT NULL,
    target_locale  VARCHAR(10)   NOT NULL,
    source_term    VARCHAR(120)  NOT NULL,
    target_term    VARCHAR(120)  NOT NULL,
    treatment      VARCHAR(20)   NOT NULL,
    notes          VARCHAR(500),
    active         BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ   NOT NULL,
    updated_at     TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_glossary_treatment CHECK (treatment IN ('KEEP', 'OFFICIAL', 'PROPER_NOUN', 'TRANSLATE'))
);

CREATE UNIQUE INDEX uq_glossary_term ON adaptation.glossary_term (source_locale, target_locale, LOWER(source_term));

-- Guia de estilo por idioma de destino (una fila). Se edita desde el panel: no vive en el codigo.
CREATE TABLE adaptation.style_guide (
    target_locale        VARCHAR(10)   PRIMARY KEY,
    narrative_voice      VARCHAR(2000),
    tone                 VARCHAR(2000),
    formality            VARCHAR(2000),
    dialogue_style       VARCHAR(2000),
    proper_nouns         VARCHAR(2000),
    terminology          VARCHAR(2000),
    cultural_adaptation  VARCHAR(2000),
    emotional_intent     VARCHAR(2000),
    additional_rules     VARCHAR(4000),
    version              INTEGER       NOT NULL DEFAULT 1,
    updated_at           TIMESTAMPTZ   NOT NULL
);

-- Punto de partida editable: terminos ilustrativos de Warcraft (contrastar con la terminologia oficial) y una guia
-- inicial. El administrador puede cambiarlos o desactivarlos desde el panel.
INSERT INTO adaptation.glossary_term (id, source_locale, target_locale, source_term, target_term, treatment, notes,
                                      active, created_at, updated_at) VALUES
    ('01960000-0000-7000-8000-000000000001', 'es', 'en', 'Eredar', 'Eredar', 'KEEP', NULL, TRUE, NOW(), NOW()),
    ('01960000-0000-7000-8000-000000000002', 'es', 'en', 'Legión Ardiente', 'Burning Legion', 'OFFICIAL', NULL, TRUE, NOW(), NOW()),
    ('01960000-0000-7000-8000-000000000003', 'es', 'en', 'Naaru', 'Naaru', 'KEEP', NULL, TRUE, NOW(), NOW()),
    ('01960000-0000-7000-8000-000000000004', 'es', 'en', 'Argus', 'Argus', 'PROPER_NOUN', NULL, TRUE, NOW(), NOW()),
    ('01960000-0000-7000-8000-000000000005', 'es', 'en', 'Bastión', 'Bastion', 'OFFICIAL', NULL, TRUE, NOW(), NOW());

INSERT INTO adaptation.style_guide (target_locale, narrative_voice, tone, formality, dialogue_style, proper_nouns,
                                    terminology, cultural_adaptation, emotional_intent, additional_rules, version,
                                    updated_at) VALUES
    ('en',
     'Keep the narrative person and point of view of the original (first or third person) in every paragraph.',
     'Epic fantasy prose, evocative but clear; match the rhythm of the original sentences.',
     'Natural literary English; characters keep the register (formal, archaic, casual) they use in Spanish.',
     'Keep dialogues as direct speech, with English punctuation (quotation marks) instead of Spanish dashes.',
     'Never translate or change proper names unless the glossary says so.',
     'Use the official English Warcraft terminology; when unsure, keep the original term.',
     'Adapt idioms and expressions so they sound natural in English, without changing their meaning.',
     'Preserve the emotional intent and intensity of each scene.',
     NULL, 1, NOW());
