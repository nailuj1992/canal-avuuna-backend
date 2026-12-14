package co.com.canalavuuna.persistence.twitch;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;

public interface TwitchClipJpaRepository extends JpaRepository<TwitchClipEntity, String> {

    /** Sin los ocultos. */
    @Query(value = "select c from TwitchClipEntity c where not exists"
            + " (select 1 from HiddenClipEntity h where h.clipId = c.id)",
            countQuery = "select count(c) from TwitchClipEntity c where not exists"
                    + " (select 1 from HiddenClipEntity h where h.clipId = c.id)")
    Page<TwitchClipEntity> findVisible(Pageable pageable);

    @Query("select count(c) from TwitchClipEntity c where not exists"
            + " (select 1 from HiddenClipEntity h where h.clipId = c.id)")
    long countVisible();

    @Modifying
    @Query("delete from TwitchClipEntity c where c.id not in :ids")
    int deleteByIdNotIn(@Param("ids") Collection<String> ids);
}
