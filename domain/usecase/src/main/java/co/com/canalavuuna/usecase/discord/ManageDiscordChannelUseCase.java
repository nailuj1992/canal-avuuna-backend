package co.com.canalavuuna.usecase.discord;

import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.DiscordStatus;
import co.com.canalavuuna.model.discord.exceptions.DiscordNotConfiguredException;
import co.com.canalavuuna.model.discord.exceptions.DiscordNotConnectedException;
import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
import co.com.canalavuuna.model.discord.gateways.DiscordChannelRepository;
import co.com.canalavuuna.model.discord.gateways.DiscordClient;

import java.time.Clock;
import java.util.Objects;

/**
 * Conectar, ajustar y desconectar desde el panel el canal de Discord donde se anuncian los capitulos. El administrador
 * elige servidor y canal en la pantalla de Discord; el back guarda el webhook que Discord crea ahi.
 */
public class ManageDiscordChannelUseCase {

    private final DiscordChannelRepository channels;
    private final DiscordClient discord;
    private final Clock clock;

    public ManageDiscordChannelUseCase(DiscordChannelRepository channels, DiscordClient discord, Clock clock) {
        this.channels = channels;
        this.discord = discord;
        this.clock = clock;
    }

    public DiscordStatus status() {
        return new DiscordStatus(discord.isConfigured(), channels.find().orElse(null));
    }

    public String authorizationUrl(String state) {
        requireConfigured();
        return discord.authorizationUrl(state);
    }

    /**
     * Guarda el canal elegido. Si ya habia otro, lo reemplaza y borra su webhook en Discord. El rol a mencionar se
     * conserva solo si el nuevo canal es del mismo servidor (los roles son de cada servidor).
     */
    public DiscordChannel connect(String code) {
        requireConfigured();
        DiscordChannel connected = discord.connect(code, clock.instant());
        DiscordChannel previous = channels.find().orElse(null);
        if (previous != null && previous.guildId().equals(connected.guildId())) {
            connected = connected.withRole(previous.roleId());
        }
        channels.save(connected);
        if (previous != null && !previous.webhookId().equals(connected.webhookId())) {
            deleteQuietly(previous);
        }
        return connected;
    }

    public DiscordChannel updateRole(String roleId) {
        DiscordChannel channel = channels.find().orElseThrow(DiscordNotConnectedException::new);
        DiscordChannel updated = channel.withRole(roleId);
        if (!Objects.equals(channel.roleId(), updated.roleId())) {
            channels.save(updated);
        }
        return updated;
    }

    /** Envia un mensaje de prueba al canal; el resultado queda como "ultimo envio" en el panel. */
    public void sendTest() {
        DiscordChannel channel = channels.find().orElseThrow(DiscordNotConnectedException::new);
        try {
            discord.sendTest(channel);
        } catch (DiscordRequestFailedException e) {
            channels.recordResult(channel.webhookId(), e.getDetail(), clock.instant());
            throw e;
        }
        channels.recordResult(channel.webhookId(), null, clock.instant());
    }

    /** Deja de anunciar y borra el webhook en Discord. Sin canal conectado no hace nada. */
    public void disconnect() {
        channels.find().ifPresent(channel -> {
            channels.delete();
            deleteQuietly(channel);
        });
    }

    private void requireConfigured() {
        if (!discord.isConfigured()) {
            throw new DiscordNotConfiguredException();
        }
    }

    /** Si Discord no responde, el webhook queda huerfano pero ya no se usa: el administrador puede borrarlo a mano. */
    private void deleteQuietly(DiscordChannel channel) {
        try {
            discord.deleteWebhook(channel);
        } catch (RuntimeException ignored) {
            // Nada mas que hacer: el canal ya no esta conectado.
        }
    }
}
