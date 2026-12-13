package co.com.canalavuuna.usecase.discord;

import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.exceptions.DiscordNotConfiguredException;
import co.com.canalavuuna.model.discord.exceptions.DiscordNotConnectedException;
import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
import co.com.canalavuuna.model.discord.exceptions.InvalidDiscordRoleException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ManageDiscordChannelUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-12T15:00:00Z");
    private final DiscordFakes.Channels channels = new DiscordFakes.Channels();
    private final DiscordFakes.Client discord = new DiscordFakes.Client();
    private final ManageDiscordChannelUseCase manage = new ManageDiscordChannelUseCase(channels, discord,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void connectsTheChannelChosenInDiscord() {
        discord.nextConnection = DiscordFakes.channel("111", "222", NOW);

        manage.connect("code");

        assertThat(manage.status().configured()).isTrue();
        assertThat(manage.status().channel().webhookId()).isEqualTo("111");
        assertThat(manage.status().channel().channelUrl()).isEqualTo("https://discord.com/channels/222/555");
    }

    @Test
    void withoutDiscordAppItCannotConnect() {
        discord.configured = false;

        assertThat(manage.status().configured()).isFalse();
        assertThatThrownBy(() -> manage.authorizationUrl("s")).isInstanceOf(DiscordNotConfiguredException.class);
        assertThatThrownBy(() -> manage.connect("code")).isInstanceOf(DiscordNotConfiguredException.class);
    }

    @Test
    void reconnectingReplacesTheChannelDeletesTheOldWebhookAndKeepsTheRoleInTheSameServer() {
        channels.current = DiscordFakes.channel("111", "222", NOW).withRole("999");

        discord.nextConnection = DiscordFakes.channel("112", "222", NOW);
        manage.connect("code");
        assertThat(channels.current.webhookId()).isEqualTo("112");
        assertThat(channels.current.roleId()).isEqualTo("999");
        assertThat(discord.deleted).containsExactly("111");

        discord.nextConnection = DiscordFakes.channel("113", "333", NOW);
        manage.connect("code");
        assertThat(channels.current.roleId()).isNull();
    }

    @Test
    void failedConnectionKeepsTheCurrentChannel() {
        channels.current = DiscordFakes.channel("111", "222", NOW);
        discord.failNext = true;

        assertThatThrownBy(() -> manage.connect("code")).isInstanceOf(DiscordRequestFailedException.class);
        assertThat(channels.current.webhookId()).isEqualTo("111");
    }

    @Test
    void roleIsOptionalAndMustBeNumeric() {
        assertThatThrownBy(() -> manage.updateRole("1")).isInstanceOf(DiscordNotConnectedException.class);
        channels.current = DiscordFakes.channel("111", "222", NOW);

        assertThat(manage.updateRole(" 987 ").roleId()).isEqualTo("987");
        assertThatThrownBy(() -> manage.updateRole("@lectores")).isInstanceOf(InvalidDiscordRoleException.class);
        assertThat(channels.current.roleId()).isEqualTo("987");
        assertThat(manage.updateRole("").roleId()).isNull();
    }

    @Test
    void testMessageRecordsTheResult() {
        assertThatThrownBy(manage::sendTest).isInstanceOf(DiscordNotConnectedException.class);
        channels.current = DiscordFakes.channel("111", "222", NOW);

        discord.failNext = true;
        assertThatThrownBy(manage::sendTest).isInstanceOf(DiscordRequestFailedException.class);
        assertThat(channels.current.lastError()).isEqualTo("HTTP 500: boom");

        manage.sendTest();
        assertThat(discord.tests).containsExactly("111");
        assertThat(channels.current.lastError()).isNull();
    }

    @Test
    void disconnectDeletesTheWebhookEvenIfDiscordFails() {
        manage.disconnect();
        assertThat(discord.deleted).isEmpty();

        channels.current = DiscordFakes.channel("111", "222", NOW);
        discord.failNext = true;
        manage.disconnect();

        assertThat(channels.current).isNull();
    }

    @Test
    void channelDataIsValidatedAndTheTokenNeverPrinted() {
        DiscordChannel channel = DiscordFakes.channel("111", "222", NOW);
        assertThat(channel.toString()).doesNotContain(channel.webhookToken());
        assertThatThrownBy(() -> DiscordChannel.connected("111", "../x", "222", "555", null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DiscordChannel.connected("abc", "token", "222", "555", null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(channel.withError("x".repeat(500), NOW).lastError()).hasSize(300);
    }
}
