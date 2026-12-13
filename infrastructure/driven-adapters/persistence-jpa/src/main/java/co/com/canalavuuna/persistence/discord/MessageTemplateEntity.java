package co.com.canalavuuna.persistence.discord;

import co.com.canalavuuna.model.discord.Mention;
import co.com.canalavuuna.model.discord.MessageKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(schema = "discord", name = "message_template")
@Getter
@Setter
@NoArgsConstructor
public class MessageTemplateEntity {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private MessageKind kind;

    /** null = el texto por defecto. */
    @Column(length = 1800)
    private String text;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Mention mention;

    @Column(name = "role_id", length = 20)
    private String roleId;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
