-- Un canal de Discord por tipo de anuncio: capitulos, videos de YouTube y directos de Twitch. Tabla nueva (aditiva: la
-- version anterior del back, que aun puede estar desplegada, sigue usando discord.channel; esa tabla se borra en una
-- migracion posterior). webhook_token es SECRETO: nunca sale por la API ni entra en los respaldos.
CREATE TABLE discord.webhook (
    purpose       VARCHAR(20)  PRIMARY KEY CHECK (purpose IN ('CHAPTERS', 'YOUTUBE', 'LIVE')),
    webhook_id    VARCHAR(20)  NOT NULL,
    webhook_token VARCHAR(200) NOT NULL,
    guild_id      VARCHAR(20)  NOT NULL,
    channel_id    VARCHAR(20)  NOT NULL,
    webhook_name  VARCHAR(100),
    connected_at  TIMESTAMPTZ  NOT NULL,
    -- Resultado del ultimo envio: NULL = salio bien. Se muestra en el panel.
    last_error    VARCHAR(300),
    last_error_at TIMESTAMPTZ
);

-- El canal ya conectado pasa a ser el de capitulos.
INSERT INTO discord.webhook (purpose, webhook_id, webhook_token, guild_id, channel_id, webhook_name, connected_at,
                             last_error, last_error_at)
SELECT 'CHAPTERS', webhook_id, webhook_token, guild_id, channel_id, webhook_name, connected_at, last_error,
       last_error_at
FROM discord.channel;

-- Texto de cada tipo de anuncio, editable en el panel, y a quien menciona. Sin fila = texto por defecto, sin mencion.
-- text NULL = el texto por defecto (asi un cambio del texto por defecto llega a quien nunca lo edito).
CREATE TABLE discord.message_template (
    kind       VARCHAR(20)   PRIMARY KEY CHECK (kind IN ('CHAPTER', 'VIDEO', 'SHORT', 'PREMIERE', 'LIVE')),
    text       VARCHAR(1800),
    mention    VARCHAR(20)   NOT NULL CHECK (mention IN ('NONE', 'ROLE', 'EVERYONE', 'HERE')),
    role_id    VARCHAR(20),
    updated_at TIMESTAMPTZ   NOT NULL
);

-- El rol que ya se mencionaba en los capitulos pasa a su plantilla.
INSERT INTO discord.message_template (kind, text, mention, role_id, updated_at)
SELECT 'CHAPTER', NULL, 'ROLE', role_id, now() FROM discord.channel WHERE role_id IS NOT NULL;

-- Videos del canal de YouTube ya vistos por el job de anuncios: cada uno se anuncia (o se descarta) una sola vez. Un
-- estreno programado queda PENDING hasta que empieza.
CREATE TABLE youtube.upload_announcement (
    video_id        VARCHAR(20) PRIMARY KEY,
    status          VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'ANNOUNCED', 'SKIPPED')),
    scheduled_start TIMESTAMPTZ,
    first_seen_at   TIMESTAMPTZ NOT NULL,
    updated_at      TIMESTAMPTZ NOT NULL
);
CREATE INDEX upload_announcement_pending_idx ON youtube.upload_announcement (scheduled_start)
    WHERE status = 'PENDING';

-- Esquema twitch: el canal cuyos directos se anuncian y su suscripcion EventSub. Como mucho una fila.
-- secret es SECRETO (firma los avisos de Twitch): nunca sale por la API ni entra en los respaldos.
CREATE SCHEMA IF NOT EXISTS twitch;

CREATE TABLE twitch.subscription (
    id                SMALLINT     PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    broadcaster_id    VARCHAR(20)  NOT NULL,
    login             VARCHAR(25)  NOT NULL,
    display_name      VARCHAR(100),
    subscription_id   VARCHAR(64),
    secret            VARCHAR(100) NOT NULL,
    status            VARCHAR(64)  NOT NULL,
    last_stream_id    VARCHAR(64),
    last_announced_at TIMESTAMPTZ,
    connected_at      TIMESTAMPTZ  NOT NULL,
    checked_at        TIMESTAMPTZ  NOT NULL
);
