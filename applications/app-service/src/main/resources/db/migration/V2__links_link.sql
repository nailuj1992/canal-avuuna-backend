-- Esquema links: la lista oficial de enlaces (redes sociales, canales, comunidad).
-- CREATE SCHEMA aqui y no solo en spring.flyway.schemas: Flyway solo crea esquemas en la primera migracion de una base.
CREATE SCHEMA IF NOT EXISTS links;

CREATE TABLE links.link (
    id          UUID         PRIMARY KEY,
    platform    VARCHAR(20)  NOT NULL,
    label       VARCHAR(60)  NOT NULL,
    url         VARCHAR(500) NOT NULL,
    description VARCHAR(160),
    visible     BOOLEAN      NOT NULL,
    position    INTEGER      NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_link_url_https CHECK (lower(url) LIKE 'https://%')
);

CREATE INDEX ix_link_position ON links.link (position, created_at);
