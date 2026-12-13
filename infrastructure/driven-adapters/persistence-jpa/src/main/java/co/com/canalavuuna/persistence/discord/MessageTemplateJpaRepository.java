package co.com.canalavuuna.persistence.discord;

import co.com.canalavuuna.model.discord.MessageKind;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageTemplateJpaRepository extends JpaRepository<MessageTemplateEntity, MessageKind> {
}
