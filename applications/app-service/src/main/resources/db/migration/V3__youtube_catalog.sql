-- Esquema youtube: copia local del canal principal (la API de YouTube se consulta solo al sincronizar).
CREATE SCHEMA IF NOT EXISTS youtube;

-- Videos publicos subidos al canal. id = id de YouTube.
CREATE TABLE youtube.video (
    id               VARCHAR(20)  PRIMARY KEY,
    title            VARCHAR(200) NOT NULL,
    published_at     TIMESTAMPTZ  NOT NULL,
    duration_seconds INTEGER      NOT NULL,
    thumbnail_url    VARCHAR(500),
    view_count       BIGINT,
    is_short         BOOLEAN      NOT NULL,
    -- false: is_short se estimo por la duracion porque no se pudo confirmar; se reintenta en la siguiente sincronizacion.
    short_verified   BOOLEAN      NOT NULL
);

CREATE INDEX ix_video_kind_published ON youtube.video (is_short, published_at DESC);

-- Playlists publicas del canal.
CREATE TABLE youtube.playlist (
    id            VARCHAR(64)   PRIMARY KEY,
    title         VARCHAR(200)  NOT NULL,
    description   VARCHAR(5000),
    thumbnail_url VARCHAR(500),
    published_at  TIMESTAMPTZ   NOT NULL
);

-- Videos de cada playlist, en el orden de YouTube. Solo videos del catalogo.
CREATE TABLE youtube.playlist_video (
    playlist_id VARCHAR(64) NOT NULL REFERENCES youtube.playlist (id) ON DELETE CASCADE,
    position    INTEGER     NOT NULL,
    video_id    VARCHAR(20) NOT NULL REFERENCES youtube.video (id) ON DELETE CASCADE,
    PRIMARY KEY (playlist_id, position)
);

CREATE INDEX ix_playlist_video_video ON youtube.playlist_video (video_id);

-- Historial de sincronizaciones (para el panel).
CREATE TABLE youtube.sync_run (
    id             UUID        PRIMARY KEY,
    trigger_type   VARCHAR(20) NOT NULL,
    status         VARCHAR(20) NOT NULL,
    started_at     TIMESTAMPTZ NOT NULL,
    finished_at    TIMESTAMPTZ,
    video_count    INTEGER     NOT NULL DEFAULT 0,
    short_count    INTEGER     NOT NULL DEFAULT 0,
    playlist_count INTEGER     NOT NULL DEFAULT 0,
    error          VARCHAR(500)
);

CREATE INDEX ix_sync_run_started ON youtube.sync_run (started_at DESC);
