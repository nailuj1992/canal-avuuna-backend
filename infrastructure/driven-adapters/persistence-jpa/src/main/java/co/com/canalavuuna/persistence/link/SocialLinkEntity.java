package co.com.canalavuuna.persistence.link;

import co.com.canalavuuna.model.link.Platform;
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
import java.util.UUID;

@Entity
@Table(schema = "links", name = "link")
@Getter
@Setter
@NoArgsConstructor
public class SocialLinkEntity {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "platform", nullable = false, length = 20)
    private Platform platform;

    @Column(name = "label", nullable = false, length = 60)
    private String label;

    @Column(name = "url", nullable = false, length = 500)
    private String url;

    @Column(name = "description", length = 160)
    private String description;

    @Column(name = "visible", nullable = false)
    private boolean visible;

    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
