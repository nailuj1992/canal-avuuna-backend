-- Esquema discord: el canal donde se anuncian los capitulos, conectado desde el panel (OAuth2 webhook.incoming).
CREATE SCHEMA IF NOT EXISTS discord;

-- Como mucho una fila (id = 1). webhook_token es SECRETO (permite escribir en el canal): nunca sale por la API ni entra
-- en los respaldos.
CREATE TABLE discord.channel (
    id            SMALLINT     PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    webhook_id    VARCHAR(20)  NOT NULL,
    webhook_token VARCHAR(200) NOT NULL,
    guild_id      VARCHAR(20)  NOT NULL,
    channel_id    VARCHAR(20)  NOT NULL,
    webhook_name  VARCHAR(100),
    role_id       VARCHAR(20),
    connected_at  TIMESTAMPTZ  NOT NULL,
    -- Resultado del ultimo envio: NULL = salio bien. Se muestra en el panel.
    last_error    VARCHAR(300),
    last_error_at TIMESTAMPTZ
);
