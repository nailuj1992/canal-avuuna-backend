package co.com.canalavuuna.api.rest.discord.dto;

/** {@code roleId}: id numerico del rol a mencionar; vacio o null = no mencionar a nadie. */
public record DiscordRoleRequest(String roleId) {
}
