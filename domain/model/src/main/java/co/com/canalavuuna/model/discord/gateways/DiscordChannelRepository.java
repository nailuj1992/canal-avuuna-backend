package co.com.canalavuuna.model.discord.gateways;

import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.DiscordPurpose;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Los canales conectados: uno como mucho por {@link DiscordPurpose}. */
public interface DiscordChannelRepository {

    Optional<DiscordChannel> find(DiscordPurpose purpose);

    List<DiscordChannel> findAll();

    /** Reemplaza el que hubiera para su {@code purpose}. */
    void save(DiscordChannel channel);

    void delete(DiscordPurpose purpose);

    /**
     * Guarda el resultado del ultimo envio ({@code lastError} null = salio bien) solo si el canal conectado para
     * {@code purpose} sigue siendo {@code webhookId}: si lo desconectaron o cambiaron mientras tanto, no lo revive.
     */
    void recordResult(DiscordPurpose purpose, String webhookId, String lastError, Instant at);
}
