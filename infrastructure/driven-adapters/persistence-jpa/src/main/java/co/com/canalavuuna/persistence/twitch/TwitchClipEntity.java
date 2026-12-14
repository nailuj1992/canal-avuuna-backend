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
@Table(schema = "twitch", name = "clip")
@Getter
@Setter
@NoArgsConstructor
public class TwitchClipEntity {

    @Id
    @Column(length = 100)
    private String id;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(name = "creator_name", length = 100)
    private String creatorName;

    @Column(name = "view_count", nullable = false)
    private long viewCount;

    @Column(name = "duration_seconds", nullable = false)
    private double durationSeconds;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "thumbnail_url", length = 500)
    private String thumbnailUrl;
}
