package co.com.canalavuuna.usecase.discord;

import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.DiscordPurpose;
import co.com.canalavuuna.model.discord.Mention;
import co.com.canalavuuna.model.discord.MessageKind;
import co.com.canalavuuna.model.discord.MessageTemplate;
import co.com.canalavuuna.model.discord.exceptions.DiscordNotConfiguredException;
import co.com.canalavuuna.model.discord.exceptions.DiscordNotConnectedException;
import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;
import co.com.canalavuuna.model.twitch.gateways.TwitchClient;
import co.com.canalavuuna.model.twitch.gateways.TwitchSubscriptionRepository;
import co.com.canalavuuna.model.youtube.gateways.VideoCatalogRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static co.com.canalavuuna.model.discord.DiscordPurpose.CHAPTERS;
import static co.com.canalavuuna.model.discord.DiscordPurpose.LIVE;
import static co.com.canalavuuna.model.discord.DiscordPurpose.YOUTUBE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ManageDiscordChannelUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-12T15:00:00Z");
    private final DiscordFakes.Setup setup = new DiscordFakes.Setup(Clock.fixed(NOW, ZoneOffset.UTC));
    private final DiscordFakes.Channels channels = setup.channels;
    private final DiscordFakes.Client discord = setup.client;
    private final SampleAnnouncementUseCase samples = new SampleAnnouncementUseCase(
            Stubs.empty(ChapterRepository.class), Stubs.empty(BookRepository.class),
            Stubs.empty(StoryRepository.class), (story, book, chapter) -> "https://front.test/share/" + chapter,
            Stubs.empty(VideoCatalogRepository.class), Stubs.empty(TwitchSubscriptionRepository.class),
            Stubs.empty(TwitchClient.class), Clock.fixed(NOW, ZoneOffset.UTC));
    private final ManageDiscordChannelUseCase manage = new ManageDiscordChannelUseCase(channels, setup.templates,
            discord, setup.delivery, samples, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void connectsOneChannelPerPurpose() {
        discord.nextConnection = DiscordFakes.channel(CHAPTERS, "111", "222", NOW);
        manage.connect("code", CHAPTERS);
        discord.nextConnection = DiscordFakes.channel(YOUTUBE, "112", "222", NOW);
        manage.connect("code", YOUTUBE);

        assertThat(manage.status().configured()).isTrue();
        assertThat(manage.status().channels()).extracting(DiscordChannel::purpose)
                .containsExactlyInAnyOrder(CHAPTERS, YOUTUBE);
        assertThat(channels.get(CHAPTERS).channelUrl()).isEqualTo("https://discord.com/channels/222/555");
        assertThat(discord.deleted).isEmpty();
    }

    @Test
    void withoutDiscordAppItCannotConnect() {
        discord.configured = false;

        assertThat(manage.status().configured()).isFalse();
        assertThatThrownBy(() -> manage.authorizationUrl("s")).isInstanceOf(DiscordNotConfiguredException.class);
        assertThatThrownBy(() -> manage.connect("code", LIVE)).isInstanceOf(DiscordNotConfiguredException.class);
    }

    @Test
    void reconnectingReplacesOnlyThatPurposeAndDeletesItsOldWebhook() {
        channels.save(DiscordFakes.channel(CHAPTERS, "111", "222", NOW));
        channels.save(DiscordFakes.channel(LIVE, "120", "222", NOW));

        discord.nextConnection = DiscordFakes.channel(CHAPTERS, "112", "222", NOW);
        manage.connect("code", CHAPTERS);

        assertThat(channels.get(CHAPTERS).webhookId()).isEqualTo("112");
        assertThat(channels.get(LIVE).webhookId()).isEqualTo("120");
        assertThat(discord.deleted).containsExactly("111");
    }

    @Test
    void failedConnectionKeepsTheCurrentChannel() {
        channels.save(DiscordFakes.channel(CHAPTERS, "111", "222", NOW));
        discord.failNext = true;

        assertThatThrownBy(() -> manage.connect("code", CHAPTERS)).isInstanceOf(DiscordRequestFailedException.class);
        assertThat(channels.get(CHAPTERS).webhookId()).isEqualTo("111");
    }

    @Test
    void withoutContentTheTestUsesSampleDataWithoutNotifyingAndRecordsTheResult() {
        assertThatThrownBy(() -> manage.sendTest(MessageKind.PREMIERE))
                .isInstanceOf(DiscordNotConnectedException.class);
        channels.save(DiscordFakes.channel(YOUTUBE, "111", "222", NOW));
        setup.templates.save(new MessageTemplate(MessageKind.PREMIERE, "Estreno: {titulo}\n{enlace}",
                Mention.EVERYONE, null));

        discord.failNext = true;
        assertThatThrownBy(() -> manage.sendTest(MessageKind.PREMIERE))
                .isInstanceOf(DiscordRequestFailedException.class);
        assertThat(channels.get(YOUTUBE).lastError()).isEqualTo("HTTP 500: boom");

        manage.sendTest(MessageKind.PREMIERE);
        assertThat(discord.sent).singleElement().satisfies(sent -> {
            assertThat(sent.purpose()).isEqualTo(YOUTUBE);
            assertThat(sent.notifies()).isFalse();
            assertThat(sent.message().content())
                    .isEqualTo("@everyone Estreno: Estreno de ejemplo\nhttps://www.youtube.com/@avuuna");
        });
        assertThat(channels.get(YOUTUBE).lastError()).isNull();
    }

    @Test
    void disconnectDeletesTheWebhookEvenIfDiscordFails() {
        manage.disconnect(CHAPTERS);
        assertThat(discord.deleted).isEmpty();

        channels.save(DiscordFakes.channel(CHAPTERS, "111", "222", NOW));
        channels.save(DiscordFakes.channel(YOUTUBE, "112", "222", NOW));
        discord.failNext = true;
        manage.disconnect(CHAPTERS);

        assertThat(channels.current).containsOnlyKeys(YOUTUBE);
    }

    @Test
    void channelDataIsValidatedAndTheTokenNeverPrinted() {
        DiscordChannel channel = DiscordFakes.channel(CHAPTERS, "111", "222", NOW);
        assertThat(channel.toString()).doesNotContain(channel.webhookToken());
        assertThatThrownBy(() -> DiscordChannel.connected(CHAPTERS, "111", "../x", "222", "555", null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DiscordChannel.connected(CHAPTERS, "abc", "token", "222", "555", null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DiscordChannel.connected(null, "111", "token", "222", "555", null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(channel.withError("x".repeat(500), NOW).lastError()).hasSize(300);
    }

    @Test
    void everyKindGoesToItsChannel() {
        assertThat(MessageKind.CHAPTER.purpose()).isEqualTo(CHAPTERS);
        assertThat(MessageKind.VIDEO.purpose()).isEqualTo(YOUTUBE);
        assertThat(MessageKind.SHORT.purpose()).isEqualTo(YOUTUBE);
        assertThat(MessageKind.PREMIERE.purpose()).isEqualTo(YOUTUBE);
        assertThat(MessageKind.LIVE.purpose()).isEqualTo(DiscordPurpose.LIVE);
    }
}
