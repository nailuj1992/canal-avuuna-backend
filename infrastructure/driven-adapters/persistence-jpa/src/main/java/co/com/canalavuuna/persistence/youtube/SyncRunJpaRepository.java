package co.com.canalavuuna.persistence.youtube;

import co.com.canalavuuna.model.youtube.SyncRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SyncRunJpaRepository extends JpaRepository<SyncRunEntity, UUID> {

    Optional<SyncRunEntity> findFirstByOrderByStartedAtDesc();

    Optional<SyncRunEntity> findFirstByStatusOrderByStartedAtDesc(SyncRun.Status status);

    List<SyncRunEntity> findByStatus(SyncRun.Status status);
}
