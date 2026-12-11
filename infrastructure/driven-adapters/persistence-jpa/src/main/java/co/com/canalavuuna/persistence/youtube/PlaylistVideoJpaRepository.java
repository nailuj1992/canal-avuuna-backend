package co.com.canalavuuna.persistence.youtube;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface PlaylistVideoJpaRepository extends JpaRepository<PlaylistVideoEntity, PlaylistVideoId> {

    /** [playlistId, cantidad de videos] por playlist. */
    @Query("select pv.playlistId, count(pv) from PlaylistVideoEntity pv group by pv.playlistId")
    List<Object[]> countByPlaylist();

    long countByPlaylistId(String playlistId);
}
