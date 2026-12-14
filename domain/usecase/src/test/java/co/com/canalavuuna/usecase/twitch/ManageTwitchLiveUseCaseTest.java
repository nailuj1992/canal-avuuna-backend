package co.com.canalavuuna.usecase.twitch;

import co.com.canalavuuna.model.discord.DiscordPurpose;
import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
import co.com.canalavuuna.model.discord.DiscordCard;
import co.com.canalavuuna.model.discord.DiscordMessage;
import co.com.canalavuuna.model.twitch.TwitchStream;
import co.com.canalavuuna.model.twitch.TwitchSubscription;
import co.com.canalavuuna.model.twitch.TwitchUser;
import co.com.canalavuuna.model.twitch.clip.TwitchClip;
import co.com.canalavuuna.model.twitch.exceptions.InvalidTwitchLoginException;
import co.com.canalavuuna.model.twitch.exceptions.TwitchNotConfiguredException;
import co.com.canalavuuna.model.twitch.exceptions.TwitchRequestFailedException;
import co.com.canalavuuna.model.twitch.exceptions.TwitchUserNotFoundException;
import co.com.canalavuuna.model.twitch.gateways.TwitchClient;
import co.com.canalavuuna.model.twitch.gateways.TwitchSubscriptionRepository;
import co.com.canalavuuna.usecase.discord.DiscordFakes;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ManageTwitchLiveUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-12T15:00:00Z");
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final FakeTwitch twitch = new FakeTwitch();
    private final Subscriptions subscriptions = new Subscriptions();
    private final DiscordFakes.Setup discord = new DiscordFakes.Setup(clock);
    private final ClipFakes.Channels channels = new ClipFakes.Channels();
    private final ManageTwitchLiveUseCase manage = new ManageTwitchLiveUseCase(twitch, subscriptions,
            discord.delivery, channels, clock);

    @Test
    void connectSubscribesWithANewSecretSavedBeforehand() {
        TwitchSubscription sub = manage.connect("  Nailuj_ ");

        assertThat(sub.login()).isEqualTo("nailuj_");
        assertThat(sub.displayName()).isEqualTo("Nailuj_");
        assertThat(sub.subscriptionId()).isEqualTo("sub-1");
        assertThat(sub.status()).isEqualTo(TwitchSubscription.PENDING);
        assertThat(sub.secret()).hasSize(64).isEqualTo(twitch.secrets.getFirst());
        assertThat(twitch.secretSavedWhenSubscribing).isTrue();
        assertThat(sub.toString()).doesNotContain(sub.secret());
        assertThat(manage.callbackSecret()).contains(sub.secret());
        assertThat(channels.current.login()).isEqualTo("nailuj_");
    }

    @Test
    void theClipsChannelIsOnlySetWhenThereIsNoneAndSurvivesDisconnecting() {
        manage.connect("nailuj_");
        manage.connect("otro_canal");

        assertThat(channels.current.login()).isEqualTo("nailuj_");

        manage.disconnect();

        assertThat(channels.current.login()).isEqualTo("nailuj_");
    }

    @Test
    void connectValidatesTheLoginAndTheConfiguration() {
        assertThatThrownBy(() -> manage.connect("no valido!")).isInstanceOf(InvalidTwitchLoginException.class);
        assertThatThrownBy(() -> manage.connect("ab")).isInstanceOf(InvalidTwitchLoginException.class);
        assertThatThrownBy(() -> manage.connect("nadie")).isInstanceOf(TwitchUserNotFoundException.class);
        twitch.configured = false;
        assertThatThrownBy(() -> manage.connect("nailuj_")).isInstanceOf(TwitchNotConfiguredException.class);
        assertThat(subscriptions.current).isNull();
    }

    @Test
    void reconnectingRemovesTheOldSubscription() {
        manage.connect("nailuj_");
        TwitchSubscription second = manage.connect("otro_canal");

        assertThat(twitch.unsubscribed).containsExactly("sub-1");
        assertThat(second.subscriptionId()).isEqualTo("sub-2");
        assertThat(twitch.secrets.get(0)).isNotEqualTo(twitch.secrets.get(1));
    }

    @Test
    void verificationArrivingBeforeTheSubscribeResponseIsKept() {
        twitch.verifyDuringSubscribe = () -> manage.markVerified("sub-1");

        assertThat(manage.connect("nailuj_").status()).isEqualTo(TwitchSubscription.ENABLED);
        assertThat(subscriptions.current.status()).isEqualTo(TwitchSubscription.ENABLED);
    }

    @Test
    void failedSubscribeLeavesItSavedForTheJobToRetry() {
        twitch.failSubscribe = true;
        assertThatThrownBy(() -> manage.connect("nailuj_")).isInstanceOf(TwitchRequestFailedException.class);
        assertThat(subscriptions.current.subscriptionId()).isNull();

        twitch.failSubscribe = false;
        manage.reconcile();
        assertThat(subscriptions.current.subscriptionId()).isEqualTo("sub-1");
    }

    @Test
    void reconcileRecreatesALostOrRevokedSubscription() {
        manage.connect("nailuj_");
        twitch.statuses.put("sub-1", TwitchSubscription.ENABLED);
        manage.reconcile();
        assertThat(subscriptions.current.subscriptionId()).isEqualTo("sub-1");
        assertThat(subscriptions.current.status()).isEqualTo(TwitchSubscription.ENABLED);

        manage.markRevoked("sub-1", "authorization_revoked");
        twitch.statuses.put("sub-1", "notification_failures_exceeded");
        manage.reconcile();
        assertThat(twitch.unsubscribed).containsExactly("sub-1");
        assertThat(subscriptions.current.subscriptionId()).isEqualTo("sub-2");

        twitch.statuses.clear();
        manage.reconcile();
        assertThat(subscriptions.current.subscriptionId()).isEqualTo("sub-3");
    }

    @Test
    void statusRefreshesAPendingVerification() {
        manage.connect("nailuj_");
        twitch.statuses.put("sub-1", TwitchSubscription.ENABLED);

        assertThat(manage.status().subscription().status()).isEqualTo(TwitchSubscription.ENABLED);
        assertThat(manage.status().configured()).isTrue();
    }

    @Test
    void streamOnlineIsAnnouncedOnceWithTitleAndGame() {
        discord.connect(DiscordPurpose.LIVE, NOW);
        manage.connect("nailuj_");
        twitch.stream = Optional.of(new TwitchStream("st-1", "Jugando *algo*", "Hades II", 3L,
                "https://static-cdn.jtvnw.net/previews-ttv/live_user_nailuj_-1280x720.jpg?t=1", NOW));

        assertThat(manage.streamOnline("b-nailuj_", "st-1", "nailuj_", "Nailuj_")).isTrue();
        assertThat(manage.streamOnline("b-nailuj_", "st-1", "nailuj_", "Nailuj_")).isFalse();

        assertThat(discord.client.sent).singleElement().satisfies(sent -> {
            assertThat(sent.purpose()).isEqualTo(DiscordPurpose.LIVE);
            assertThat(sent.message().content()).isEqualTo("🔴 ¡**Nailuj\\_** está en directo!");
            DiscordCard card = sent.message().card();
            assertThat(card.authorName()).isEqualTo("Nailuj_ está en directo en Twitch");
            assertThat(card.authorIconUrl()).isEqualTo("https://static-cdn.jtvnw.net/jtv_user_pictures/nailuj_.png");
            // En la tarjeta el titulo va tal cual: un embed no interpreta markdown en el titulo.
            assertThat(card.title()).isEqualTo("Jugando *algo*");
            assertThat(card.url()).isEqualTo("https://www.twitch.tv/nailuj_");
            assertThat(card.fields()).extracting(DiscordCard.Field::name, DiscordCard.Field::value)
                    .containsExactly(org.assertj.core.groups.Tuple.tuple("Categoría", "Hades II"),
                            org.assertj.core.groups.Tuple.tuple("Espectadores", "3"));
            assertThat(card.imageUrl()).startsWith("https://static-cdn.jtvnw.net/previews-ttv/");
            assertThat(card.timestamp()).isEqualTo(NOW);
            assertThat(card.buttonLabel()).isEqualTo("Ver directo");
        });
    }

    @Test
    void streamWithoutDetailsOmitsTheirLines() {
        discord.connect(DiscordPurpose.LIVE, NOW);
        manage.connect("nailuj_");
        twitch.failStreams = true;

        manage.streamOnline("b-nailuj_", "st-1", "nailuj_", "");

        DiscordMessage message = discord.client.sent.getFirst().message();
        assertThat(message.content()).isEqualTo("🔴 ¡**nailuj\\_** está en directo!");
        assertThat(message.card().title()).isEqualTo("Directo en Twitch");
        assertThat(message.card().fields()).isEmpty();
        assertThat(message.card().imageUrl()).isNull();
    }

    @Test
    void streamOnlineWithoutChannelOrForAnotherBroadcasterIsIgnored() {
        manage.connect("nailuj_");
        assertThat(manage.streamOnline("b-nailuj_", "st-1", "nailuj_", "Nailuj_")).isFalse();

        discord.connect(DiscordPurpose.LIVE, NOW);
        assertThat(manage.streamOnline("otro", "st-2", "otro", "Otro")).isFalse();
        assertThat(discord.client.sent).isEmpty();
        // No quedo reclamado: cuando hay canal se anuncia.
        assertThat(manage.streamOnline("b-nailuj_", "st-1", "nailuj_", "Nailuj_")).isTrue();
    }

    @Test
    void failedDiscordDeliveryCanBeRetried() {
        discord.connect(DiscordPurpose.LIVE, NOW);
        manage.connect("nailuj_");
        discord.client.failNext = true;

        assertThatThrownBy(() -> manage.streamOnline("b-nailuj_", "st-1", "nailuj_", "Nailuj_"))
                .isInstanceOf(DiscordRequestFailedException.class);
        assertThat(manage.streamOnline("b-nailuj_", "st-1", "nailuj_", "Nailuj_")).isTrue();
    }

    @Test
    void disconnectRemovesTheSubscriptionEvenIfTwitchFails() {
        manage.connect("nailuj_");
        twitch.failUnsubscribe = true;

        manage.disconnect();

        assertThat(subscriptions.current).isNull();
        assertThat(manage.callbackSecret()).isEmpty();
    }

    final class FakeTwitch implements TwitchClient {
        boolean configured = true;
        boolean failSubscribe;
        boolean failUnsubscribe;
        boolean failStreams;
        boolean secretSavedWhenSubscribing;
        Runnable verifyDuringSubscribe = () -> { };
        Optional<TwitchStream> stream = Optional.empty();
        final List<String> secrets = new ArrayList<>();
        final List<String> unsubscribed = new ArrayList<>();
        final Map<String, String> statuses = new HashMap<>();
        private int next;

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public Optional<TwitchUser> findUser(String login) {
            return login.equals("nadie") ? Optional.empty()
                    : Optional.of(new TwitchUser("b-" + login, login, Character.toUpperCase(login.charAt(0))
                    + login.substring(1), "https://static-cdn.jtvnw.net/jtv_user_pictures/" + login + ".png"));
        }

        @Override
        public String subscribeToStreamOnline(String broadcasterId, String secret) {
            if (failSubscribe) {
                throw new TwitchRequestFailedException("HTTP 500");
            }
            secretSavedWhenSubscribing = subscriptions.current != null
                    && secret.equals(subscriptions.current.secret());
            secrets.add(secret);
            String id = "sub-" + (++next);
            verifyDuringSubscribe.run();
            return id;
        }

        @Override
        public Optional<String> subscriptionStatus(String subscriptionId) {
            return Optional.ofNullable(statuses.get(subscriptionId));
        }

        @Override
        public void unsubscribe(String subscriptionId) {
            if (failUnsubscribe) {
                throw new TwitchRequestFailedException("HTTP 500");
            }
            unsubscribed.add(subscriptionId);
        }

        @Override
        public Optional<TwitchStream> currentStream(String broadcasterId) {
            if (failStreams) {
                throw new TwitchRequestFailedException("HTTP 500");
            }
            return stream;
        }

        @Override
        public List<TwitchClip> clips(String broadcasterId, Instant from, Instant to) {
            return List.of();
        }
    }

    static final class Subscriptions implements TwitchSubscriptionRepository {
        TwitchSubscription current;

        @Override
        public Optional<TwitchSubscription> find() {
            return Optional.ofNullable(current);
        }

        @Override
        public void save(TwitchSubscription subscription) {
            current = subscription;
        }

        @Override
        public void delete() {
            current = null;
        }

        @Override
        public boolean claimStream(String broadcasterId, String streamId, Instant at) {
            if (current == null || !current.broadcasterId().equals(broadcasterId)
                    || streamId.equals(current.lastStreamId())) {
                return false;
            }
            current = new TwitchSubscription(current.broadcasterId(), current.login(), current.displayName(),
                    current.subscriptionId(), current.secret(), current.status(), streamId, at,
                    current.connectedAt(), current.checkedAt());
            return true;
        }

        @Override
        public void releaseStream(String broadcasterId, String streamId) {
            if (current != null && streamId.equals(current.lastStreamId())) {
                current = new TwitchSubscription(current.broadcasterId(), current.login(), current.displayName(),
                        current.subscriptionId(), current.secret(), current.status(), null, null,
                        current.connectedAt(), current.checkedAt());
            }
        }
    }
}
