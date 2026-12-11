package co.com.canalavuuna.persistence.youtube;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(schema = "youtube", name = "video")
@Getter
@Setter
@NoArgsConstructor
public class VideoEntity {

    @Id
    @Column(length = 20)
    private String id;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "published_at", nullable = false)
    private Instant publishedAt;

    @Column(name = "duration_seconds", nullable = false)
    private int durationSeconds;

    @Column(name = "thumbnail_url", length = 500)
    private String thumbnailUrl;

    @Column(name = "view_count")
    private Long viewCount;

    @Column(name = "is_short", nullable = false)
    private boolean isShort;

    @Column(name = "short_verified", nullable = false)
    private boolean shortVerified;
}
