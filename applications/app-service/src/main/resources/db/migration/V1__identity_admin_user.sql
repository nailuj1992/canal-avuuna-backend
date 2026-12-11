-- Esquema identity: administradores del sitio (cuentas de GitHub de la lista de permitidos que ya iniciaron sesion).
-- El permiso lo da la lista ADMIN_ALLOWED_GITHUB_IDS; esta tabla registra quien es quien para auditar y mostrar.
-- El esquema lo crea Flyway (spring.flyway.create-schemas).

CREATE TABLE identity.admin_user (
    id            UUID         PRIMARY KEY,
    github_id     BIGINT       NOT NULL,
    github_login  VARCHAR(100) NOT NULL,
    display_name  VARCHAR(200) NOT NULL,
    avatar_url    VARCHAR(500),
    created_at    TIMESTAMPTZ  NOT NULL,
    last_login_at TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_admin_user_github_id UNIQUE (github_id)
);
