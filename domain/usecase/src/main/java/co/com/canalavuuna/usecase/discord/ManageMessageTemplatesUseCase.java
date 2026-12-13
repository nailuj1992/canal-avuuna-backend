package co.com.canalavuuna.usecase.discord;

import co.com.canalavuuna.model.discord.Mention;
import co.com.canalavuuna.model.discord.MessageKind;
import co.com.canalavuuna.model.discord.MessageTemplate;
import co.com.canalavuuna.model.discord.gateways.MessageTemplateRepository;

import java.util.Arrays;
import java.util.List;

/** Los textos de los anuncios y a quien mencionan, editables desde el panel. */
public class ManageMessageTemplatesUseCase {

    private final MessageTemplateRepository templates;

    public ManageMessageTemplatesUseCase(MessageTemplateRepository templates) {
        this.templates = templates;
    }

    public List<MessageTemplate> list() {
        return Arrays.stream(MessageKind.values()).map(templates::find).toList();
    }

    /** Valida (lanza {@code InvalidMessageTemplateException} o {@code InvalidDiscordRoleException}) y guarda. */
    public MessageTemplate update(MessageKind kind, String text, Mention mention, String roleId) {
        MessageTemplate template = new MessageTemplate(kind, text, mention, roleId);
        templates.save(template);
        return template;
    }

    /** Vuelve al texto por defecto; la mencion elegida se conserva. */
    public MessageTemplate resetText(MessageKind kind) {
        MessageTemplate current = templates.find(kind);
        MessageTemplate reset = new MessageTemplate(kind, kind.defaultText(), current.mention(), current.roleId());
        templates.save(reset);
        return reset;
    }
}
