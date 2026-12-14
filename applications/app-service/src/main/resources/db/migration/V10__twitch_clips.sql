-- Clips de Twitch. Aditiva: la version anterior del back no usa estas tablas.

-- El canal de Twitch del sitio (de el salen los clips). Independiente de los avisos de directo (twitch.subscription):
-- desconectar los avisos no lo quita. Como mucho una fila; se llena con el canal que ya anunciaba directos.
CREATE TABLE twitch.channel (
    id             SMALLINT     PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    broadcaster_id VARCHAR(20)  NOT NULL,
    login          VARCHAR(25)  NOT NULL,
    display_name   VARCHAR(100),
    connected_at   TIMESTAMPTZ  NOT NULL
);

INSERT INTO twitch.channel (id, broadcaster_id, login, display_name, connected_at)
SELECT 1, broadcaster_id, login, display_name, connected_at
FROM twitch.subscription;

-- Copia de los clips del canal; cada sincronizacion la reemplaza entera.
CREATE TABLE twitch.clip (
    id               VARCHAR(100)     PRIMARY KEY,
    title            VARCHAR(255)     NOT NULL,
    creator_name     VARCHAR(100),
    view_count       BIGINT           NOT NULL,
    duration_seconds DOUBLE PRECISION NOT NULL,
    created_at       TIMESTAMPTZ      NOT NULL,
    thumbnail_url    VARCHAR(500)
);

CREATE INDEX clip_popular_idx ON twitch.clip (view_count DESC, created_at DESC);
CREATE INDEX clip_recent_idx ON twitch.clip (created_at DESC);

-- Clips ocultos en el panel. Aparte de twitch.clip para que sigan ocultos si desaparecen y vuelven. Entra en los
-- respaldos.
CREATE TABLE twitch.hidden_clip (
    clip_id   VARCHAR(100) PRIMARY KEY,
    hidden_at TIMESTAMPTZ  NOT NULL
);

-- Resultado de la ultima sincronizacion de clips. Como mucho una fila.
CREATE TABLE twitch.clip_sync (
    id              SMALLINT     PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    last_run_at     TIMESTAMPTZ  NOT NULL,
    last_success_at TIMESTAMPTZ,
    last_error      VARCHAR(500)
);
