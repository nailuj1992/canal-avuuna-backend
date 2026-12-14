package co.com.canalavuuna.persistence.twitch;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(schema = "twitch", name = "hidden_clip")
@Getter
@Setter
@NoArgsConstructor
public class HiddenClipEntity {

    @Id
    @Column(name = "clip_id", length = 100)
    private String clipId;

    @Column(name = "hidden_at", nullable = false)
    private Instant hiddenAt;
}
