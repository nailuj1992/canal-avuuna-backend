package co.com.canalavuuna.persistence.youtube;

import co.com.canalavuuna.model.youtube.TrackedUpload;
import co.com.canalavuuna.model.youtube.gateways.TrackedUploadRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
public class TrackedUploadRepositoryAdapter implements TrackedUploadRepository {

    private final UploadAnnouncementJpaRepository jpa;

    public TrackedUploadRepositoryAdapter(UploadAnnouncementJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isEmpty() {
        return jpa.count() == 0;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, TrackedUpload> findByIds(Collection<String> videoIds) {
        if (videoIds.isEmpty()) {
            return Map.of();
        }
        return jpa.findAllById(videoIds).stream().map(TrackedUploadRepositoryAdapter::toModel)
                .collect(Collectors.toMap(TrackedUpload::videoId, Function.identity()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TrackedUpload> findPending(int limit) {
        return jpa.findByStatus(TrackedUpload.Status.PENDING, PageRequest.of(0, limit)).stream()
                .map(TrackedUploadRepositoryAdapter::toModel).toList();
    }

    @Override
    @Transactional
    public void save(TrackedUpload upload) {
        UploadAnnouncementEntity entity = jpa.findById(upload.videoId()).orElseGet(UploadAnnouncementEntity::new);
        entity.setVideoId(upload.videoId());
        entity.setStatus(upload.status());
        entity.setScheduledStart(upload.scheduledStart());
        entity.setFirstSeenAt(upload.firstSeenAt());
        entity.setUpdatedAt(upload.updatedAt());
        jpa.save(entity);
    }

    private static TrackedUpload toModel(UploadAnnouncementEntity e) {
        return new TrackedUpload(e.getVideoId(), e.getStatus(), e.getScheduledStart(), e.getFirstSeenAt(),
                e.getUpdatedAt());
    }
}
