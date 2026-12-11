package co.com.canalavuuna.model.youtube;

import java.util.List;

/** Todo lo publico del canal en un momento: los videos subidos y las playlists. */
public record ChannelSnapshot(List<VideoDetails> videos, List<Playlist> playlists) {

    public ChannelSnapshot {
        videos = List.copyOf(videos);
        playlists = List.copyOf(playlists);
    }
}
