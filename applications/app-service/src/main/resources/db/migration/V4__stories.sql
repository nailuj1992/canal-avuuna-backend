-- Esquema stories: la saga de Avuuna, por libros y capitulos.
CREATE SCHEMA IF NOT EXISTS stories;

CREATE TABLE stories.book (
    id          UUID          PRIMARY KEY,
    kind        VARCHAR(20)   NOT NULL,
    title       VARCHAR(150)  NOT NULL,
    slug        VARCHAR(80)   NOT NULL,
    description VARCHAR(1000),
    position    INTEGER       NOT NULL,
    created_at  TIMESTAMPTZ   NOT NULL,
    updated_at  TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_book_slug UNIQUE (slug)
);

-- publish_at: NULL = borrador; futura = programado; pasada = publicado. Lo publico se filtra por fecha al leer.
CREATE TABLE stories.chapter (
    id          UUID          PRIMARY KEY,
    book_id     UUID          NOT NULL REFERENCES stories.book (id),
    title       VARCHAR(150)  NOT NULL,
    slug        VARCHAR(80)   NOT NULL,
    content     TEXT          NOT NULL,
    word_count  INTEGER       NOT NULL,
    position    INTEGER       NOT NULL,
    publish_at  TIMESTAMPTZ,
    version     INTEGER       NOT NULL,
    created_at  TIMESTAMPTZ   NOT NULL,
    updated_at  TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_chapter_book_slug UNIQUE (book_id, slug)
);

CREATE INDEX ix_chapter_book_position ON stories.chapter (book_id, position);
