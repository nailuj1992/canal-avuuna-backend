package co.com.canalavuuna.persistence.twitch;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface HiddenClipJpaRepository extends JpaRepository<HiddenClipEntity, String> {

    @Query("select h.clipId from HiddenClipEntity h where h.clipId in :ids")
    List<String> findHiddenAmong(@Param("ids") Collection<String> ids);

    @Query("select h.clipId from HiddenClipEntity h order by h.clipId")
    List<String> findAllIds();

    @Query("select count(h) from HiddenClipEntity h"
            + " where exists (select 1 from TwitchClipEntity c where c.id = h.clipId)")
    long countInCatalog();
}
