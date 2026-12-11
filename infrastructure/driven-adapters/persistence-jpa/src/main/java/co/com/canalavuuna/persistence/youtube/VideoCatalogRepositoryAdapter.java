package co.com.canalavuuna.persistence.youtube;

import co.com.canalavuuna.model.shared.PageResult;
import co.com.canalavuuna.model.youtube.Playlist;
import co.com.canalavuuna.model.youtube.PlaylistSummary;
import co.com.canalavuuna.model.youtube.Video;
import co.com.canalavuuna.model.youtube.VideoKind;
import co.com.canalavuuna.model.youtube.gateways.VideoCatalogRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
public class VideoCatalogRepositoryAdapter implements VideoCatalogRepository {

    private final VideoJpaRepository videos;
    private final PlaylistJpaRepository playlists;
    private final PlaylistVideoJpaRepository playlistVideos;

    public VideoCatalogRepositoryAdapter(VideoJpaRepository videos, PlaylistJpaRepository playlists,
                                         PlaylistVideoJpaRepository playlistVideos) {
        this.videos = videos;
        this.playlists = playlists;
        this.playlistVideos = playlistVideos;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Boolean> findVerifiedShortFlags() {
        return videos.findByShortVerifiedTrue().stream()
                .collect(Collectors.toMap(VideoEntity::getId, VideoEntity::isShort));
    }

    @Override
    @Transactional(readOnly = true)
    public long countVideos() {
        return videos.count();
    }

    /**
     * Todo en una transaccion: la pagina publica ve el catalogo anterior o el nuevo, nunca uno a medias. Las playlists
     * se reescriben enteras (son pocas); los videos se actualizan en su sitio y se borran los que ya no estan.
     */
    @Override
    @Transactional
    public void replaceCatalog(List<Video> newVideos, List<Playlist> newPlaylists) {
        playlistVideos.deleteAllInBatch();
        playlists.deleteAllInBatch();
        if (newVideos.isEmpty()) {
            videos.deleteAllInBatch();
        } else {
            Map<String, VideoEntity> existing = videos.findAllById(newVideos.stream().map(Video::id).toList())
                    .stream().collect(Collectors.toMap(VideoEntity::getId, Function.identity()));
            List<VideoEntity> entities = new ArrayList<>(newVideos.size());
            for (Video video : newVideos) {
                VideoEntity entity = existing.getOrDefault(video.id(), new VideoEntity());
                copy(video, entity);
                entities.add(entity);
            }
            videos.saveAll(entities);
            videos.flush();
            videos.deleteByIdNotIn(newVideos.stream().map(Video::id).toList());
        }
        List<PlaylistEntity> playlistEntities = newPlaylists.stream().map(p -> {
            PlaylistEntity entity = new PlaylistEntity();
            entity.setId(p.id());
            entity.setTitle(p.title());
            entity.setDescription(p.description() == null || p.description().isBlank() ? null : p.description());
            entity.setThumbnailUrl(p.thumbnailUrl());
            entity.setPublishedAt(p.publishedAt());
            return entity;
        }).toList();
        playlists.saveAll(playlistEntities);
        playlists.flush();
        List<PlaylistVideoEntity> items = new ArrayList<>();
        for (Playlist playlist : newPlaylists) {
            for (int i = 0; i < playlist.videoIds().size(); i++) {
                items.add(new PlaylistVideoEntity(playlist.id(), i, playlist.videoIds().get(i)));
            }
        }
        playlistVideos.saveAll(items);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<Video> findVideos(VideoKind kind, boolean newestFirst, int page, int size) {
        Sort.Direction direction = newestFirst ? Sort.Direction.DESC : Sort.Direction.ASC;
        Page<VideoEntity> result = videos.findByIsShort(kind == VideoKind.SHORT,
                PageRequest.of(page, size, Sort.by(direction, "publishedAt").and(Sort.by(direction, "id"))));
        return new PageResult<>(result.getContent().stream().map(VideoCatalogRepositoryAdapter::toDomain).toList(),
                page, size, result.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public long count(VideoKind kind) {
        return videos.countByIsShort(kind == VideoKind.SHORT);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PlaylistSummary> findPlaylists() {
        Map<String, Long> counts = new HashMap<>();
        for (Object[] row : playlistVideos.countByPlaylist()) {
            counts.put((String) row[0], ((Number) row[1]).longValue());
        }
        return playlists.findAllByOrderByPublishedAtDesc().stream()
                .filter(p -> counts.getOrDefault(p.getId(), 0L) > 0)
                .map(p -> toSummary(p, counts.get(p.getId())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PlaylistSummary> findPlaylist(String playlistId) {
        return playlists.findById(playlistId).map(p -> toSummary(p, playlistVideos.countByPlaylistId(p.getId())));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Video> findPlaylistVideos(String playlistId) {
        return videos.findPlaylistVideos(playlistId).stream().map(VideoCatalogRepositoryAdapter::toDomain).toList();
    }

    private static void copy(Video video, VideoEntity entity) {
        entity.setId(video.id());
        entity.setTitle(video.title());
        entity.setPublishedAt(video.publishedAt());
        entity.setDurationSeconds(video.durationSeconds());
        entity.setThumbnailUrl(video.thumbnailUrl());
        entity.setViewCount(video.viewCount());
        entity.setShort(video.isShort());
        entity.setShortVerified(video.shortVerified());
    }

    private static Video toDomain(VideoEntity e) {
        return new Video(e.getId(), e.getTitle(), e.getPublishedAt(), e.getDurationSeconds(), e.getThumbnailUrl(),
                e.getViewCount(), e.isShort(), e.isShortVerified());
    }

    private static PlaylistSummary toSummary(PlaylistEntity p, long count) {
        return new PlaylistSummary(p.getId(), p.getTitle(), p.getDescription(), p.getThumbnailUrl(),
                p.getPublishedAt(), (int) count);
    }
}
