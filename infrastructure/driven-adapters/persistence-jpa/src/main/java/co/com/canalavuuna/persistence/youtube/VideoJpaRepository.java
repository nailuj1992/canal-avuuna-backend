package co.com.canalavuuna.persistence.youtube;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface VideoJpaRepository extends JpaRepository<VideoEntity, String> {

    Page<VideoEntity> findByIsShort(boolean isShort, Pageable pageable);

    long countByIsShort(boolean isShort);

    List<VideoEntity> findByShortVerifiedTrue();

    @Modifying
    @Query("delete from VideoEntity v where v.id not in :ids")
    int deleteByIdNotIn(@Param("ids") Collection<String> ids);

    @Query("""
            select v from PlaylistVideoEntity pv join VideoEntity v on v.id = pv.videoId
            where pv.playlistId = :playlistId order by pv.position""")
    List<VideoEntity> findPlaylistVideos(@Param("playlistId") String playlistId);
}
