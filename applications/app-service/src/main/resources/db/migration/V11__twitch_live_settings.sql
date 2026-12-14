-- Ajustes de los avisos de directo, desde el panel. Aditiva: la version anterior del back no usa esta tabla.
-- Independiente de twitch.subscription: desconectar el canal no los borra. Como mucho una fila; sin fila se usan los
-- valores por defecto.
CREATE TABLE twitch.live_settings (
    id                     SMALLINT    PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    announce_delay_seconds INTEGER     NOT NULL CHECK (announce_delay_seconds BETWEEN 0 AND 600),
    updated_at             TIMESTAMPTZ NOT NULL
);
