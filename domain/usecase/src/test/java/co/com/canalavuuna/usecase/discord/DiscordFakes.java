package co.com.canalavuuna.usecase.discord;

import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
import co.com.canalavuuna.model.discord.gateways.DiscordChannelRepository;
import co.com.canalavuuna.model.discord.gateways.DiscordClient;
import co.com.canalavuuna.model.story.ChapterRelease;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Discord y el repositorio del canal, en memoria. */
public final class DiscordFakes {

    private DiscordFakes() {
    }

    public static DiscordChannel channel(String webhookId, String guildId, Instant now) {
        return DiscordChannel.connected(webhookId, "token-" + webhookId, guildId, "555", "Avuuna", now);
    }

    public static final class Channels implements DiscordChannelRepository {
        public DiscordChannel current;

        @Override
        public Optional<DiscordChannel> find() {
            return Optional.ofNullable(current);
        }

        @Override
        public void save(DiscordChannel channel) {
            current = channel;
        }

        @Override
        public void delete() {
            current = null;
        }

        @Override
        public void recordResult(String webhookId, String lastError, Instant at) {
            if (current != null && current.webhookId().equals(webhookId)) {
                current = lastError == null ? current.withoutError() : current.withError(lastError, at);
            }
        }
    }

    public static final class Client implements DiscordClient {
        public final List<ChapterRelease> announced = new ArrayList<>();
        public final List<String> tests = new ArrayList<>();
        public final List<String> deleted = new ArrayList<>();
        public boolean configured = true;
        public boolean failNext;
        public DiscordChannel nextConnection;

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public String authorizationUrl(String state) {
            return "https://discord.test/oauth2/authorize?state=" + state;
        }

        @Override
        public DiscordChannel connect(String code, Instant now) {
            fail();
            return nextConnection;
        }

        @Override
        public void announce(DiscordChannel channel, ChapterRelease release) {
            fail();
            announced.add(release);
        }

        @Override
        public void sendTest(DiscordChannel channel) {
            fail();
            tests.add(channel.webhookId());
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
