package co.com.canalavuuna.model.discord.gateways;

import co.com.canalavuuna.model.discord.DiscordChannel;

import java.time.Instant;
import java.util.Optional;

/** El canal conectado (uno o ninguno). */
public interface DiscordChannelRepository {

    Optional<DiscordChannel> find();

    /** Reemplaza el que hubiera. */
    void save(DiscordChannel channel);

    void delete();

    /**
     * Guarda el resultado del ultimo envio ({@code lastError} null = salio bien) solo si el canal conectado sigue siendo
     * {@code webhookId}: si lo desconectaron mientras tanto, no lo revive.
     */
    void recordResult(String webhookId, String lastError, Instant at);
}
