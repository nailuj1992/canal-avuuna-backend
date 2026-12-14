package co.com.canalavuuna.usecase.twitch;

import co.com.canalavuuna.model.shared.PageResult;
import co.com.canalavuuna.model.twitch.TwitchChannel;
import co.com.canalavuuna.model.twitch.TwitchStream;
import co.com.canalavuuna.model.twitch.TwitchUser;
import co.com.canalavuuna.model.twitch.clip.ClipOrder;
import co.com.canalavuuna.model.twitch.clip.ClipSyncState;
import co.com.canalavuuna.model.twitch.clip.TwitchClip;
import co.com.canalavuuna.model.twitch.exceptions.TwitchRequestFailedException;
import co.com.canalavuuna.model.twitch.gateways.TwitchChannelRepository;
import co.com.canalavuuna.model.twitch.gateways.TwitchClient;
import co.com.canalavuuna.model.twitch.gateways.TwitchClipRepository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Fakes en memoria para los clips. */
final class ClipFakes {

    private ClipFakes() {
    }

    static TwitchClip clip(String id, long views, String createdAt) {
        return new TwitchClip(id, "Clip " + id, "fan", views, 30.5, Instant.parse(createdAt),
                "https://static-cdn.jtvnw.net/" + id + ".jpg", false);
    }

    static final class Twitch implements TwitchClient {
        boolean configured = true;
        /** broadcasterId -> clips de Twitch. */
        final Map<String, List<TwitchClip>> clips = new LinkedHashMap<>();
        final List<Instant[]> windows = new ArrayList<>();
        Instant failFrom;

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public Optional<TwitchUser> findUser(String login) {
            return login.equals("nadie") ? Optional.empty() : Optional.of(new TwitchUser("b-" + login, login,
                    login.toUpperCase()));
        }

        @Override
        public String subscribeToStreamOnline(String broadcasterId, String secret) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<String> subscriptionStatus(String subscriptionId) {
            return Optional.empty();
        }

        @Override
        public void unsubscribe(String subscriptionId) {
        }

        @Override
        public Optional<TwitchStream> currentStream(String broadcasterId) {
            return Optional.empty();
        }

        @Override
        public List<TwitchClip> clips(String broadcasterId, Instant from, Instant to) {
            windows.add(new Instant[]{from, to});
            if (failFrom != null && !from.isBefore(failFrom)) {
                throw new TwitchRequestFailedException("Twitch clips HTTP 500");
            }
            return clips.getOrDefault(broadcasterId, List.of()).stream()
                    .filter(c -> !c.createdAt().isBefore(from) && c.createdAt().isBefore(to)).toList();
        }
    }

    static final class Channels implements TwitchChannelRepository {
        TwitchChannel current;

        @Override
        public Optional<TwitchChannel> find() {
            return Optional.ofNullable(current);
        }

        @Override
        public void save(TwitchChannel channel) {
            current = channel;
        }

        @Override
        public void delete() {
            current = null;
        }
    }

    static final class Clips implements TwitchClipRepository {
        final Map<String, TwitchClip> stored = new LinkedHashMap<>();
        final Set<String> hidden = new LinkedHashSet<>();
        ClipSyncState state;

        @Override
        public void replaceAll(List<TwitchClip> clips) {
            stored.clear();
            clips.forEach(c -> stored.put(c.id(), c));
        }

        @Override
        public void deleteAll() {
            stored.clear();
        }

        @Override
        public PageResult<TwitchClip> find(ClipOrder order, boolean includeHidden, int page, int size) {
            Comparator<TwitchClip> sort = order == ClipOrder.RECENT
                    ? Comparator.comparing(TwitchClip::createdAt).reversed()
                    : Comparator.comparingLong(TwitchClip::viewCount).reversed();
            List<TwitchClip> all = stored.values().stream().filter(c -> includeHidden || !hidden.contains(c.id()))
                    .map(c -> new TwitchClip(c.id(), c.title(), c.creatorName(), c.viewCount(), c.durationSeconds(),
                            c.createdAt(), c.thumbnailUrl(), hidden.contains(c.id())))
                    .sorted(sort).toList();
            return new PageResult<>(all.stream().skip((long) page * size).limit(size).toList(), page, size,
                    all.size());
        }

        @Override
        public long count(boolean includeHidden) {
            return stored.keySet().stream().filter(id -> includeHidden || !hidden.contains(id)).count();
        }

        @Override
        public long countHidden() {
            return stored.keySet().stream().filter(hidden::contains).count();
        }

        @Override
        public boolean exists(String clipId) {
            return stored.containsKey(clipId);
        }

        @Override
        public void setHidden(String clipId, boolean hide) {
            if (hide) {
                hidden.add(clipId);
            } else {
                hidden.remove(clipId);
            }
        }

        @Override
        public List<String> hiddenIds() {
            return List.copyOf(hidden);
        }

        @Override
        public Optional<ClipSyncState> findSyncState() {
            return Optional.ofNullable(state);
        }

        @Override
        public void saveSyncState(ClipSyncState newState) {
            state = newState;
        }
    }
}
