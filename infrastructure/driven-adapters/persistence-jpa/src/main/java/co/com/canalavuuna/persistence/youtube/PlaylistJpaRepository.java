package co.com.canalavuuna.persistence.youtube;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PlaylistJpaRepository extends JpaRepository<PlaylistEntity, String> {

    List<PlaylistEntity> findAllByOrderByPublishedAtDesc();
}
