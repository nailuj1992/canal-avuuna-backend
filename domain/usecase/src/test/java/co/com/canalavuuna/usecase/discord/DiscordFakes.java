package co.com.canalavuuna.usecase.discord;

import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.DiscordMessage;
import co.com.canalavuuna.model.discord.DiscordPurpose;
import co.com.canalavuuna.model.discord.MessageKind;
import co.com.canalavuuna.model.discord.MessageTemplate;
import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
import co.com.canalavuuna.model.discord.gateways.DiscordChannelRepository;
import co.com.canalavuuna.model.discord.gateways.DiscordClient;
import co.com.canalavuuna.model.discord.gateways.MessageTemplateRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Discord, los canales y las plantillas, en memoria. */
public final class DiscordFakes {

    private DiscordFakes() {
    }

    public static DiscordChannel channel(DiscordPurpose purpose, String webhookId, String guildId, Instant now) {
        return DiscordChannel.connected(purpose, webhookId, "token-" + webhookId, guildId, "555", "Avuuna", now);
    }

    /** Todo lo necesario para anunciar, conectado entre si. */
    public static final class Setup {
        public final Channels channels = new Channels();
        public final Templates templates = new Templates();
        public final Client client = new Client();
        public final DeliverAnnouncementUseCase delivery;

        public Setup(Clock clock) {
            delivery = new DeliverAnnouncementUseCase(channels, templates, client, clock);
        }

        public Setup connect(DiscordPurpose purpose, Instant now) {
            channels.save(channel(purpose, String.valueOf(900 + purpose.ordinal()), "222", now));
            return this;
        }
    }

    public static final class Channels implements DiscordChannelRepository {
        public final Map<DiscordPurpose, DiscordChannel> current = new EnumMap<>(DiscordPurpose.class);

        public DiscordChannel get(DiscordPurpose purpose) {
            return current.get(purpose);
        }

        @Override
        public Optional<DiscordChannel> find(DiscordPurpose purpose) {
            return Optional.ofNullable(current.get(purpose));
        }

        @Override
        public List<DiscordChannel> findAll() {
            return List.copyOf(current.values());
        }

        @Override
        public void save(DiscordChannel channel) {
            current.put(channel.purpose(), channel);
        }

        @Override
        public void delete(DiscordPurpose purpose) {
            current.remove(purpose);
        }

        @Override
        public void recordResult(DiscordPurpose purpose, String webhookId, String lastError, Instant at) {
            DiscordChannel channel = current.get(purpose);
            if (channel != null && channel.webhookId().equals(webhookId)) {
                current.put(purpose, lastError == null ? channel.withoutError() : channel.withError(lastError, at));
            }
        }
    }

    public static final class Templates implements MessageTemplateRepository {
        public final Map<MessageKind, MessageTemplate> stored = new EnumMap<>(MessageKind.class);

        @Override
        public MessageTemplate find(MessageKind kind) {
            return stored.getOrDefault(kind, MessageTemplate.defaultFor(kind));
        }

        @Override
        public void save(MessageTemplate template) {
            stored.put(template.kind(), template);
        }
    }

    public record Sent(DiscordPurpose purpose, DiscordMessage message, boolean notifies) {
        /** La ultima linea: el enlace, en las plantillas por defecto. */
        public String link() {
            String[] lines = message.content().split("\n");
            return lines[lines.length - 1];
        }
    }

    public static final class Client implements DiscordClient {
        public final List<Sent> sent = new ArrayList<>();
        public final List<String> deleted = new ArrayList<>();
        public boolean configured = true;
        public boolean failNext;
        public DiscordChannel nextConnection;

        public List<String> links() {
            return sent.stream().map(Sent::link).toList();
        }

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public String authorizationUrl(String state) {
            return "https://discord.test/oauth2/authorize?state=" + state;
        }

        @Override
        public DiscordChannel connect(String code, DiscordPurpose purpose, Instant now) {
            fail();
            return nextConnection;
        }

        @Override
        public void send(DiscordChannel channel, DiscordMessage message, boolean notify) {
            fail();
            sent.add(new Sent(channel.purpose(), message, notify));
        }

        @Override
        public void deleteWebhook(DiscordChannel channel) {
            fail();
            deleted.add(channel.webhookId());
        }

        private void fail() {
            if (failNext) {
                failNext = false;
                throw new DiscordRequestFailedException("HTTP 500: boom", null);
            }
        }
    }
}
