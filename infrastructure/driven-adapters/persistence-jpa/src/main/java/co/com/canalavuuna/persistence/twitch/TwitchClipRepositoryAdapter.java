package co.com.canalavuuna.persistence.twitch;

import co.com.canalavuuna.model.shared.PageResult;
import co.com.canalavuuna.model.twitch.clip.ClipOrder;
import co.com.canalavuuna.model.twitch.clip.ClipSyncState;
import co.com.canalavuuna.model.twitch.clip.TwitchClip;
import co.com.canalavuuna.model.twitch.gateways.TwitchClipRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
public class TwitchClipRepositoryAdapter implements TwitchClipRepository {

    private final TwitchClipJpaRepository clips;
    private final HiddenClipJpaRepository hidden;
    private final ClipSyncJpaRepository syncs;
    private final Clock clock;

    public TwitchClipRepositoryAdapter(TwitchClipJpaRepository clips, HiddenClipJpaRepository hidden,
                                       ClipSyncJpaRepository syncs, Clock clock) {
        this.clips = clips;
        this.hidden = hidden;
        this.syncs = syncs;
        this.clock = clock;
    }

    /** En una transaccion: el sitio ve los clips anteriores o los nuevos, nunca una mezcla. */
    @Override
    @Transactional
    public void replaceAll(List<TwitchClip> newClips) {
        if (newClips.isEmpty()) {
            clips.deleteAllInBatch();
            return;
        }
        List<String> ids = newClips.stream().map(TwitchClip::id).toList();
        Map<String, TwitchClipEntity> existing = clips.findAllById(ids).stream()
                .collect(Collectors.toMap(TwitchClipEntity::getId, Function.identity()));
        List<TwitchClipEntity> entities = new ArrayList<>(newClips.size());
        for (TwitchClip clip : newClips) {
            TwitchClipEntity e = existing.getOrDefault(clip.id(), new TwitchClipEntity());
            e.setId(clip.id());
            e.setTitle(clip.title() == null ? "" : clip.title());
            e.setCreatorName(clip.creatorName());
            e.setViewCount(clip.viewCount());
            e.setDurationSeconds(clip.durationSeconds());
            e.setCreatedAt(clip.createdAt());
            e.setThumbnailUrl(clip.thumbnailUrl());
            entities.add(e);
        }
        clips.saveAll(entities);
        clips.flush();
        clips.deleteByIdNotIn(ids);
    }

    @Override
    @Transactional
    public void deleteAll() {
        clips.deleteAllInBatch();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<TwitchClip> find(ClipOrder order, boolean includeHidden, int page, int size) {
        Sort sort = order == ClipOrder.RECENT
                ? Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"))
                : Sort.by(Sort.Order.desc("viewCount"), Sort.Order.desc("createdAt"), Sort.Order.asc("id"));
        PageRequest request = PageRequest.of(page, size, sort);
        Page<TwitchClipEntity> result = includeHidden ? clips.findAll(request) : clips.findVisible(request);
        Set<String> hiddenIds = includeHidden && result.hasContent()
                ? new HashSet<>(hidden.findHiddenAmong(result.map(TwitchClipEntity::getId).getContent()))
                : Set.of();
        return new PageResult<>(result.map(e -> new TwitchClip(e.getId(), e.getTitle(), e.getCreatorName(),
                e.getViewCount(), e.getDurationSeconds(), e.getCreatedAt(), e.getThumbnailUrl(),
                hiddenIds.contains(e.getId()))).getContent(), page, size, result.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public long count(boolean includeHidden) {
        return includeHidden ? clips.count() : clips.countVisible();
    }

    @Override
    @Transactional(readOnly = true)
    public long countHidden() {
        return hidden.countInCatalog();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean exists(String clipId) {
        return clips.existsById(clipId);
    }

    @Override
    @Transactional
    public void setHidden(String clipId, boolean hide) {
        if (!hide) {
            hidden.deleteById(clipId);
        } else if (!hidden.existsById(clipId)) {
            HiddenClipEntity e = new HiddenClipEntity();
            e.setClipId(clipId);
            e.setHiddenAt(clock.instant());
            hidden.save(e);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> hiddenIds() {
        return hidden.findAllIds();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ClipSyncState> findSyncState() {
        return syncs.findById(ClipSyncEntity.SINGLETON)
                .map(e -> new ClipSyncState(e.getLastRunAt(), e.getLastSuccessAt(), e.getLastError()));
    }

    @Override
    @Transactional
    public void saveSyncState(ClipSyncState state) {
        ClipSyncEntity e = syncs.findById(ClipSyncEntity.SINGLETON).orElseGet(ClipSyncEntity::new);
        e.setId(ClipSyncEntity.SINGLETON);
        e.setLastRunAt(state.lastRunAt());
        e.setLastSuccessAt(state.lastSuccessAt());
        e.setLastError(state.lastError());
        syncs.save(e);
    }
}
