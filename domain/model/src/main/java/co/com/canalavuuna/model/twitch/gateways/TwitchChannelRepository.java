package co.com.canalavuuna.model.twitch.gateways;

import co.com.canalavuuna.model.twitch.TwitchChannel;

import java.util.Optional;

public interface TwitchChannelRepository {

    Optional<TwitchChannel> find();

    /** Reemplaza el que hubiera. */
    void save(TwitchChannel channel);

    void delete();
}
