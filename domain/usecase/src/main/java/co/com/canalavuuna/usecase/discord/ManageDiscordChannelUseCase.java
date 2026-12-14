package co.com.canalavuuna.usecase.discord;

import co.com.canalavuuna.model.discord.Announcement;
import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.DiscordMessage;
import co.com.canalavuuna.model.discord.DiscordPurpose;
import co.com.canalavuuna.model.discord.DiscordStatus;
import co.com.canalavuuna.model.discord.MessageKind;
import co.com.canalavuuna.model.discord.exceptions.DiscordNotConfiguredException;
import co.com.canalavuuna.model.discord.exceptions.DiscordNotConnectedException;
import co.com.canalavuuna.model.discord.gateways.DiscordChannelRepository;
import co.com.canalavuuna.model.discord.gateways.DiscordClient;
import co.com.canalavuuna.model.discord.gateways.MessageTemplateRepository;

import java.time.Clock;

/**
 * Conectar y desconectar desde el panel los canales de Discord donde se anuncia cada cosa (capitulos, videos de YouTube,
 * directos de Twitch). El administrador elige servidor y canal en la pantalla de Discord; el back guarda el webhook que
 * Discord crea ahi.
 */
public class ManageDiscordChannelUseCase {

    private final DiscordChannelRepository channels;
    private final MessageTemplateRepository templates;
    private final DiscordClient discord;
    private final DeliverAnnouncementUseCase delivery;
    private final SampleAnnouncementUseCase samples;
    private final Clock clock;

    public ManageDiscordChannelUseCase(DiscordChannelRepository channels, MessageTemplateRepository templates,
                                       DiscordClient discord, DeliverAnnouncementUseCase delivery,
                                       SampleAnnouncementUseCase samples, Clock clock) {
        this.channels = channels;
        this.templates = templates;
        this.discord = discord;
        this.delivery = delivery;
        this.samples = samples;
        this.clock = clock;
    }

    public DiscordStatus status() {
        return new DiscordStatus(discord.isConfigured(), channels.findAll());
    }

    public String authorizationUrl(String state) {
        requireConfigured();
        return discord.authorizationUrl(state);
    }

    /** Guarda el canal elegido para {@code purpose}. Si ya habia otro, lo reemplaza y borra su webhook en Discord. */
    public DiscordChannel connect(String code, DiscordPurpose purpose) {
        requireConfigured();
        DiscordChannel connected = discord.connect(code, purpose, clock.instant());
        DiscordChannel previous = channels.find(purpose).orElse(null);
        channels.save(connected);
        if (previous != null && !previous.webhookId().equals(connected.webhookId())) {
            deleteQuietly(previous);
        }
        return connected;
    }

    /**
     * Envia al canal de ese tipo su mensaje con contenido real (el ultimo capitulo, video o Short, el canal de Twitch)
     * o, si no hay, de ejemplo. La mencion se ve pero no notifica a nadie. El resultado queda como "ultimo envio" en el
     * panel.
     */
    public void sendTest(MessageKind kind) {
        DiscordChannel channel = channels.find(kind.purpose()).orElseThrow(DiscordNotConnectedException::new);
        Announcement sample = samples.announcement(kind);
        DiscordMessage message = templates.find(kind).render(sample.variables());
        delivery.send(channel, sample.card().map(message::withCard).orElse(message), false);
    }

    /** Deja de anunciar ahi y borra el webhook en Discord. Sin canal conectado no hace nada. */
    public void disconnect(DiscordPurpose purpose) {
        channels.find(purpose).ifPresent(channel -> {
            channels.delete(purpose);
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
