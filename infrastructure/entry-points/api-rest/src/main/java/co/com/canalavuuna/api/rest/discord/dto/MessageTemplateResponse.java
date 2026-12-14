package co.com.canalavuuna.api.rest.discord.dto;

import co.com.canalavuuna.model.discord.DiscordPurpose;
import co.com.canalavuuna.model.discord.Mention;
import co.com.canalavuuna.model.discord.MessageKind;
import co.com.canalavuuna.model.discord.MessageTemplate;

import java.util.List;
import java.util.Map;

/**
 * Una plantilla con lo que el panel necesita para editarla: variables admitidas, texto por defecto y datos de ejemplo
 * (para la vista previa). {@code linkRequired}: si el texto debe llevar {enlace} (todos menos los directos, que van
 * con tarjeta).
 */
public record MessageTemplateResponse(MessageKind kind, DiscordPurpose purpose, String text, String defaultText,
                                      boolean usesDefaultText, Mention mention, String roleId, List<String> variables,
                                      Map<String, String> sample, boolean linkRequired) {

    public static MessageTemplateResponse from(MessageTemplate t) {
        MessageKind kind = t.kind();
        return new MessageTemplateResponse(kind, kind.purpose(), t.text(), kind.defaultText(), t.usesDefaultText(),
                t.mention(), t.roleId(), kind.variables(), kind.sample(), kind.linkRequired());
    }
}
