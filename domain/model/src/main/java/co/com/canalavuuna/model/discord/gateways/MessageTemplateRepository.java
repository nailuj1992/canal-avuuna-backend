package co.com.canalavuuna.model.discord.gateways;

import co.com.canalavuuna.model.discord.MessageKind;
import co.com.canalavuuna.model.discord.MessageTemplate;

/** Las plantillas de los anuncios. Un tipo nunca editado usa {@link MessageTemplate#defaultFor}. */
public interface MessageTemplateRepository {

    MessageTemplate find(MessageKind kind);

    void save(MessageTemplate template);
}
