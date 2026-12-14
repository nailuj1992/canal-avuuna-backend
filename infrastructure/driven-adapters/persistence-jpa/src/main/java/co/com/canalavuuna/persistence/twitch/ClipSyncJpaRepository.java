package co.com.canalavuuna.persistence.twitch;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ClipSyncJpaRepository extends JpaRepository<ClipSyncEntity, Short> {
}
