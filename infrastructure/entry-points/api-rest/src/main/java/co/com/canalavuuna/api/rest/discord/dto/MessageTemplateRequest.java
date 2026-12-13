package co.com.canalavuuna.api.rest.discord.dto;

import co.com.canalavuuna.model.discord.Mention;

/** {@code roleId}: id numerico del rol, solo con {@code mention} ROLE. */
public record MessageTemplateRequest(String text, Mention mention, String roleId) {
}
