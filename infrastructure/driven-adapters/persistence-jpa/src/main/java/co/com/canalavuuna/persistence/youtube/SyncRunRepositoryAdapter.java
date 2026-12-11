package co.com.canalavuuna.persistence.youtube;

import co.com.canalavuuna.model.youtube.SyncRun;
import co.com.canalavuuna.model.youtube.gateways.SyncRunRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
public class SyncRunRepositoryAdapter implements SyncRunRepository {

    private final SyncRunJpaRepository jpa;

    public SyncRunRepositoryAdapter(SyncRunJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional
    public SyncRun save(SyncRun run) {
        SyncRunEntity entity = jpa.findById(run.getId()).orElseGet(SyncRunEntity::new);
        entity.setId(run.getId());
        entity.setTrigger(run.getTrigger());
        entity.setStatus(run.getStatus());
        entity.setStartedAt(run.getStartedAt());
        entity.setFinishedAt(run.getFinishedAt());
        entity.setVideoCount(run.getVideoCount());
        entity.setShortCount(run.getShortCount());
        entity.setPlaylistCount(run.getPlaylistCount());
        entity.setError(run.getError());
        return toDomain(jpa.save(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SyncRun> findLatest() {
        return jpa.findFirstByOrderByStartedAtDesc().map(SyncRunRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SyncRun> findLatestSuccessful() {
        return jpa.findFirstByStatusOrderByStartedAtDesc(SyncRun.Status.SUCCESS)
                .map(SyncRunRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SyncRun> findRunning() {
        return jpa.findByStatus(SyncRun.Status.RUNNING).stream().map(SyncRunRepositoryAdapter::toDomain).toList();
    }

    private static SyncRun toDomain(SyncRunEntity e) {
        return SyncRun.builder()
                .id(e.getId())
                .trigger(e.getTrigger())
                .status(e.getStatus())
                .startedAt(e.getStartedAt())
                .finishedAt(e.getFinishedAt())
                .videoCount(e.getVideoCount())
                .shortCount(e.getShortCount())
                .playlistCount(e.getPlaylistCount())
                .error(e.getError())
                .build();
    }
}
