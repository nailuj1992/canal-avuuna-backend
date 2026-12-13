package co.com.canalavuuna.persistence.discord;

import co.com.canalavuuna.model.discord.MessageKind;
import co.com.canalavuuna.model.discord.MessageTemplate;
import co.com.canalavuuna.model.discord.gateways.MessageTemplateRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

@Repository
public class MessageTemplateRepositoryAdapter implements MessageTemplateRepository {

    private final MessageTemplateJpaRepository jpa;
    private final Clock clock;

    public MessageTemplateRepositoryAdapter(MessageTemplateJpaRepository jpa, Clock clock) {
        this.jpa = jpa;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public MessageTemplate find(MessageKind kind) {
        return jpa.findById(kind).map(MessageTemplateRepositoryAdapter::toModel)
                .orElseGet(() -> MessageTemplate.defaultFor(kind));
    }

    @Override
    @Transactional
    public void save(MessageTemplate template) {
        MessageTemplateEntity entity = jpa.findById(template.kind()).orElseGet(MessageTemplateEntity::new);
        entity.setKind(template.kind());
        entity.setText(template.usesDefaultText() ? null : template.text());
        entity.setMention(template.mention());
        entity.setRoleId(template.roleId());
        entity.setUpdatedAt(clock.instant());
        jpa.save(entity);
    }

    private static MessageTemplate toModel(MessageTemplateEntity e) {
        String text = e.getText() == null ? e.getKind().defaultText() : e.getText();
        try {
            return new MessageTemplate(e.getKind(), text, e.getMention(), e.getRoleId());
        } catch (RuntimeException invalid) {
            // Una fila que ya no valida (p. ej. una variable que se quito): mejor el texto por defecto que no anunciar.
            return MessageTemplate.defaultFor(e.getKind());
        }
    }
}
