package co.com.canalavuuna.usecase.youtube;

import co.com.canalavuuna.model.shared.PageResult;
import co.com.canalavuuna.model.youtube.ChannelSnapshot;
import co.com.canalavuuna.model.youtube.Playlist;
import co.com.canalavuuna.model.youtube.PlaylistSummary;
import co.com.canalavuuna.model.youtube.SyncRun;
import co.com.canalavuuna.model.youtube.UploadState;
import co.com.canalavuuna.model.youtube.Video;
import co.com.canalavuuna.model.youtube.VideoKind;
import co.com.canalavuuna.model.youtube.gateways.ShortsDetector;
import co.com.canalavuuna.model.youtube.gateways.SyncRunRepository;
import co.com.canalavuuna.model.youtube.gateways.VideoCatalogRepository;
import co.com.canalavuuna.model.youtube.gateways.YoutubeChannelSource;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

final class YoutubeFakes {

    private YoutubeFakes() {
    }

    static final class Source implements YoutubeChannelSource {
        boolean configured = true;
        Supplier<ChannelSnapshot> snapshot = () -> new ChannelSnapshot(List.of(), List.of());
        /** Ultimos subidos, el mas nuevo primero. */
        final List<String> uploads = new ArrayList<>();
        /** Lo que responde la API por video (los que no estan: privados o borrados). */
        final Map<String, UploadState> states = new HashMap<>();
        final List<List<String>> fetched = new ArrayList<>();

        /** Sube un video (queda el primero de la lista). */
        void upload(UploadState state) {
            uploads.removeIf(state.id()::equals);
            uploads.addFirst(state.id());
            states.put(state.id(), state);
        }

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public String channelUrl() {
            return "https://www.youtube.com/channel/UCtest";
        }

        @Override
        public ChannelSnapshot fetchChannel() {
            return snapshot.get();
        }

        @Override
        public List<String> latestUploadIds(int max) {
            return List.copyOf(uploads.subList(0, Math.min(max, uploads.size())));
        }

        @Override
        public List<UploadState> fetchUploadStates(List<String> videoIds) {
            fetched.add(List.copyOf(videoIds));
            return videoIds.stream().filter(states::containsKey).map(states::get).toList();
        }
    }

    static final class Detector implements ShortsDetector {
        final Map<String, Optional<Boolean>> answers = new HashMap<>();
        final List<String> asked = new ArrayList<>();

        @Override
        public Optional<Boolean> isShort(String videoId) {
            asked.add(videoId);
            return answers.getOrDefault(videoId, Optional.empty());
        }
    }

    static final class Catalog implements VideoCatalogRepository {
        Map<String, Video> videos = new LinkedHashMap<>();
        List<Playlist> playlists = new ArrayList<>();

        @Override
        public Map<String, Boolean> findVerifiedShortFlags() {
            return videos.values().stream().filter(Video::shortVerified)
                    .collect(Collectors.toMap(Video::id, Video::isShort));
        }

        @Override
        public long countVideos() {
            return videos.size();
        }

        @Override
        public void replaceCatalog(List<Video> newVideos, List<Playlist> newPlaylists) {
            videos = new LinkedHashMap<>();
            newVideos.forEach(v -> videos.put(v.id(), v));
            playlists = new ArrayList<>(newPlaylists);
        }

        @Override
        public PageResult<Video> findVideos(VideoKind kind, boolean newestFirst, int page, int size) {
            Comparator<Video> order = Comparator.comparing(Video::publishedAt);
            List<Video> all = videos.values().stream().filter(v -> v.isShort() == (kind == VideoKind.SHORT))
                    .sorted(newestFirst ? order.reversed() : order).toList();
            return new PageResult<>(all.stream().skip((long) page * size).limit(size).toList(), page, size,
                    all.size());
        }

        @Override
        public long count(VideoKind kind) {
            return videos.values().stream().filter(v -> v.isShort() == (kind == VideoKind.SHORT)).count();
        }

        @Override
        public List<PlaylistSummary> findPlaylists() {
            return playlists.stream().map(p -> new PlaylistSummary(p.id(), p.title(), p.description(),
                    p.thumbnailUrl(), p.publishedAt(), p.videoIds().size())).toList();
        }

        @Override
        public Optional<PlaylistSummary> findPlaylist(String playlistId) {
            return findPlaylists().stream().filter(p -> p.id().equals(playlistId)).findFirst();
        }

        @Override
        public List<Video> findPlaylistVideos(String playlistId) {
            return playlists.stream().filter(p -> p.id().equals(playlistId)).findFirst()
                    .map(p -> p.videoIds().stream().map(videos::get).toList()).orElse(List.of());
        }
    }

    static final class Runs implements SyncRunRepository {
        final Map<UUID, SyncRun> byId = new LinkedHashMap<>();

        @Override
        public SyncRun save(SyncRun run) {
            byId.put(run.getId(), run);
            return run;
        }

        @Override
        public Optional<SyncRun> findLatest() {
            return byId.values().stream().max(Comparator.comparing(SyncRun::getStartedAt));
        }

        @Override
        public Optional<SyncRun> findLatestSuccessful() {
            return byId.values().stream().filter(r -> r.getStatus() == SyncRun.Status.SUCCESS)
                    .max(Comparator.comparing(SyncRun::getStartedAt));
        }

        @Override
        public List<SyncRun> findRunning() {
            return byId.values().stream().filter(SyncRun::isRunning).toList();
        }
    }
}
