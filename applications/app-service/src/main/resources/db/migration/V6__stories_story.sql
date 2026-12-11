-- Nivel "relato": varias sagas, cada una con su prologo, libros y epilogo. Los libros pasan a pertenecer a un relato.
CREATE TABLE stories.story (
    id          UUID          PRIMARY KEY,
    title       VARCHAR(150)  NOT NULL,
    slug        VARCHAR(80)   NOT NULL,
    description VARCHAR(1000),
    position    INTEGER       NOT NULL,
    created_at  TIMESTAMPTZ   NOT NULL,
    updated_at  TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_story_slug UNIQUE (slug)
);

ALTER TABLE stories.book ADD COLUMN story_id UUID REFERENCES stories.story (id);

-- Libros creados antes de este cambio: quedan en un primer relato (se renombra desde el panel).
INSERT INTO stories.story (id, title, slug, description, position, created_at, updated_at)
SELECT gen_random_uuid(), 'El Legado de la Luz', 'el-legado-de-la-luz', NULL, 0, now(), now()
WHERE EXISTS (SELECT 1 FROM stories.book);

UPDATE stories.book SET story_id = (SELECT id FROM stories.story ORDER BY position LIMIT 1) WHERE story_id IS NULL;

ALTER TABLE stories.book ALTER COLUMN story_id SET NOT NULL;

-- La direccion de un libro es unica dentro de su relato (/relatos/<relato>/<libro>/...).
ALTER TABLE stories.book DROP CONSTRAINT uq_book_slug;
ALTER TABLE stories.book ADD CONSTRAINT uq_book_story_slug UNIQUE (story_id, slug);

-- Un solo prologo y un solo epilogo por relato (el caso de uso lo comprueba; esto lo garantiza).
CREATE UNIQUE INDEX uq_book_story_prologue ON stories.book (story_id) WHERE kind = 'PROLOGUE';
CREATE UNIQUE INDEX uq_book_story_epilogue ON stories.book (story_id) WHERE kind = 'EPILOGUE';

CREATE INDEX ix_book_story_position ON stories.book (story_id, position);
