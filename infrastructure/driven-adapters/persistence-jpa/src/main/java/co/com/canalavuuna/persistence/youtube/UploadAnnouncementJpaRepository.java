package co.com.canalavuuna.persistence.youtube;

import co.com.canalavuuna.model.youtube.TrackedUpload;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface UploadAnnouncementJpaRepository extends JpaRepository<UploadAnnouncementEntity, String> {

    @Query("select u from UploadAnnouncementEntity u where u.status = :status"
            + " order by u.scheduledStart asc nulls last, u.videoId asc")
    List<UploadAnnouncementEntity> findByStatus(@Param("status") TrackedUpload.Status status, Pageable page);
}
