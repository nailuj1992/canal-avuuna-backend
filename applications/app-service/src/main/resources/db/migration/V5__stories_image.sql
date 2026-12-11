-- Imagenes subidas para los capitulos (el archivo vive en Supabase Storage). Sirve para auditar y limpiar huerfanas.
CREATE SCHEMA IF NOT EXISTS stories;

CREATE TABLE stories.image (
    id            UUID          PRIMARY KEY,
    storage_path  VARCHAR(300)  NOT NULL,
    public_url    VARCHAR(600)  NOT NULL,
    content_type  VARCHAR(40)   NOT NULL,
    size_bytes    BIGINT        NOT NULL,
    created_at    TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_image_path UNIQUE (storage_path)
);
