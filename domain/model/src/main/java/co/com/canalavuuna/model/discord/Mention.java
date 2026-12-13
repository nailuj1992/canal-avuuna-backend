package co.com.canalavuuna.model.discord;

/** A quien notifica un anuncio. Lo elige el administrador por tipo de mensaje; nada mas puede notificar. */
public enum Mention {
    NONE,
    /** El rol de {@code MessageTemplate.roleId}. */
    ROLE,
    EVERYONE,
    HERE
}
