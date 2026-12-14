package co.com.canalavuuna.usecase.discord;

import co.com.canalavuuna.model.discord.Announcement;
import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.DiscordMessage;
import co.com.canalavuuna.model.discord.DiscordPurpose;
import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
import co.com.canalavuuna.model.discord.gateways.DiscordChannelRepository;
import co.com.canalavuuna.model.discord.gateways.DiscordClient;
import co.com.canalavuuna.model.discord.gateways.MessageTemplateRepository;

import java.time.Clock;
import java.util.Optional;

/**
 * Publica un anuncio en el canal de su tipo, con la plantilla editada en el panel. El resultado (error o exito) queda en
 * el canal para mostrarlo en el panel.
 */
public class DeliverAnnouncementUseCase {

    private final DiscordChannelRepository channels;
    private final MessageTemplateRepository templates;
    private final DiscordClient discord;
    private final Clock clock;

    public DeliverAnnouncementUseCase(DiscordChannelRepository channels, MessageTemplateRepository templates,
                                      DiscordClient discord, Clock clock) {
        this.channels = channels;
        this.templates = templates;
        this.discord = discord;
        this.clock = clock;
    }

    public Optional<DiscordChannel> channel(DiscordPurpose purpose) {
        return channels.find(purpose);
    }

    /**
     * @throws DiscordRequestFailedException si Discord no lo acepto (el error queda en el canal).
     */
    public void deliver(DiscordChannel channel, Announcement announcement) {
        DiscordMessage message = templates.find(announcement.kind()).render(announcement.variables());
        send(channel, announcement.card().map(message::withCard).orElse(message), true);
    }

    /** Envia y guarda el resultado en el canal. {@code notify} false: la mencion no notifica (mensajes de prueba). */
    public void send(DiscordChannel channel, DiscordMessage message, boolean notify) {
        try {
            discord.send(channel, message, notify);
        } catch (DiscordRequestFailedException e) {
            // Visible en el panel (p. ej. el webhook se borro en Discord: hay que reconectar).
            channels.recordResult(channel.purpose(), channel.webhookId(), e.getDetail(), clock.instant());
            throw e;
        }
        if (channel.lastError() != null) {
            channels.recordResult(channel.purpose(), channel.webhookId(), null, clock.instant());
        }
    }
}
