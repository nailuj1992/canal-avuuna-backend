package co.com.canalavuuna.usecase.discord;

import co.com.canalavuuna.model.discord.DiscordMessage;
import co.com.canalavuuna.model.discord.Mention;
import co.com.canalavuuna.model.discord.MessageKind;
import co.com.canalavuuna.model.discord.MessageTemplate;
import co.com.canalavuuna.model.discord.exceptions.InvalidDiscordRoleException;
import co.com.canalavuuna.model.discord.exceptions.InvalidMessageTemplateException;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ManageMessageTemplatesUseCaseTest {

    private final DiscordFakes.Templates templates = new DiscordFakes.Templates();
    private final ManageMessageTemplatesUseCase manage = new ManageMessageTemplatesUseCase(templates);

    @Test
    void everyKindHasAValidDefault() {
        assertThat(manage.list()).extracting(MessageTemplate::kind).containsExactly(MessageKind.values());
        assertThat(manage.list()).allSatisfy(t -> {
            assertThat(t.usesDefaultText()).isTrue();
            assertThat(t.mention()).isEqualTo(Mention.NONE);
            if (t.kind().linkRequired()) {
                assertThat(t.render(t.kind().sample()).content()).contains(t.kind().sample().get(MessageKind.LINK));
            }
        });
    }

    @Test
    void updatesTextAndMentionAndResetKeepsTheMention() {
        MessageTemplate saved = manage.update(MessageKind.LIVE, "  ¡En directo! {titulo}\r\n{enlace}  ", Mention.ROLE,
                " 123 ");

        assertThat(saved.text()).isEqualTo("¡En directo! {titulo}\n{enlace}");
        assertThat(saved.roleId()).isEqualTo("123");
        assertThat(templates.find(MessageKind.LIVE)).isEqualTo(saved);

        MessageTemplate reset = manage.resetText(MessageKind.LIVE);
        assertThat(reset.usesDefaultText()).isTrue();
        assertThat(reset.mention()).isEqualTo(Mention.ROLE);
        assertThat(reset.roleId()).isEqualTo("123");
    }

    @Test
    void rejectsTemplatesWithoutLinkUnknownVariablesOrTooLong() {
        assertThatThrownBy(() -> manage.update(MessageKind.VIDEO, "Nuevo video {titulo}", Mention.NONE, null))
                .isInstanceOf(InvalidMessageTemplateException.class);
        assertThatThrownBy(() -> manage.update(MessageKind.VIDEO, "{juego} {enlace}", Mention.NONE, null))
                .isInstanceOf(InvalidMessageTemplateException.class);
        assertThatThrownBy(() -> manage.update(MessageKind.VIDEO, "{enlace}" + "x".repeat(1800), Mention.NONE, null))
                .isInstanceOf(InvalidMessageTemplateException.class);
        assertThatThrownBy(() -> manage.update(MessageKind.VIDEO, " ", Mention.NONE, null))
                .isInstanceOf(InvalidMessageTemplateException.class);
        assertThatThrownBy(() -> manage.update(MessageKind.VIDEO, "{enlace}", Mention.ROLE, "@lectores"))
                .isInstanceOf(InvalidDiscordRoleException.class);
        assertThatThrownBy(() -> manage.update(MessageKind.VIDEO, "{enlace}", Mention.ROLE, null))
                .isInstanceOf(InvalidDiscordRoleException.class);
        assertThat(templates.stored).isEmpty();
    }

    @Test
    void roleIsDroppedWhenTheMentionIsNotARole() {
        assertThat(manage.update(MessageKind.VIDEO, "{enlace}", Mention.HERE, "123").roleId()).isNull();
        assertThat(manage.update(MessageKind.VIDEO, "{enlace}", null, null).mention()).isEqualTo(Mention.NONE);
    }

    @Test
    void renderEscapesValuesDropsEmptyLinesAndPrefixesTheMention() {
        MessageTemplate live = new MessageTemplate(MessageKind.LIVE,
                "🔴 **{canal}**\n## {titulo}\n🎮 {juego}\n{enlace}", Mention.ROLE, "42");

        DiscordMessage message = live.render(Map.of("canal", "nailuj_", "titulo", "*Hola* @everyone <@&1>",
                "juego", "", "enlace", "https://www.twitch.tv/nailuj_"));

        assertThat(message.content()).isEqualTo("<@&42> 🔴 **nailuj\\_**\n## \\*Hola\\* @everyone \\<@&1\\>\n"
                + "https://www.twitch.tv/nailuj_");
        assertThat(message.mention()).isEqualTo(Mention.ROLE);
        assertThat(message.roleId()).isEqualTo("42");
    }

    @Test
    void renderIsCappedAtDiscordsLimit() {
        MessageTemplate template = new MessageTemplate(MessageKind.VIDEO, "{titulo} {enlace}", Mention.HERE, null);

        DiscordMessage message = template.render(Map.of("titulo", "a".repeat(3000), "enlace", "https://y.t/x"));

        assertThat(message.content()).hasSize(MessageTemplate.MAX_MESSAGE).startsWith("@here aaa");
    }
}
