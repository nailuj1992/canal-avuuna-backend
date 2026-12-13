package co.com.canalavuuna.persistence.youtube;

import co.com.canalavuuna.model.youtube.TrackedUpload;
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
@Table(schema = "youtube", name = "upload_announcement")
@Getter
@Setter
@NoArgsConstructor
public class UploadAnnouncementEntity {

    @Id
    @Column(name = "video_id", length = 20)
    private String videoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TrackedUpload.Status status;

    @Column(name = "scheduled_start")
    private Instant scheduledStart;

    @Column(name = "first_seen_at", nullable = false)
    private Instant firstSeenAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
