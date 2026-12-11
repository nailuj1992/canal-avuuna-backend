package co.com.canalavuuna.persistence.youtube;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(schema = "youtube", name = "playlist_video")
@IdClass(PlaylistVideoId.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PlaylistVideoEntity {

    @Id
    @Column(name = "playlist_id", length = 64)
    private String playlistId;

    @Id
    @Column(name = "position")
    private int position;

    @Column(name = "video_id", nullable = false, length = 20)
    private String videoId;
}
