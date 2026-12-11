package co.com.canalavuuna.model.link;

import co.com.canalavuuna.model.link.exceptions.InvalidLinkException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LinkDraftTest {

    @Test
    void trimsTextAndDropsBlankDescription() {
        LinkDraft draft = new LinkDraft(Platform.TWITCH, "  Twitch  ", " https://www.twitch.tv/avuuna ", "  ", true);

        assertThat(draft.label()).isEqualTo("Twitch");
        assertThat(draft.url()).isEqualTo("https://www.twitch.tv/avuuna");
        assertThat(draft.description()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "javascript:alert(1)",
            "JAVASCRIPT:alert(1)",
            "data:text/html,<script>alert(1)</script>",
            "http://www.twitch.tv/avuuna",
            "https://",
            "https://user:pass@example.com",
            "twitch.tv/avuuna",
            "https://exa mple.com",
            ""
    })
    void rejectsAnythingButHttpsUrls(String url) {
        assertThatThrownBy(() -> new LinkDraft(Platform.OTHER, "Link", url, null, true))
                .isInstanceOf(InvalidLinkException.class);
    }

    @Test
    void acceptsUppercaseScheme() {
        assertThat(new LinkDraft(Platform.OTHER, "Link", "HTTPS://example.com", null, true).url())
                .isEqualTo("HTTPS://example.com");
    }

    @Test
    void rejectsMissingPlatformAndBadLengths() {
        assertThatThrownBy(() -> new LinkDraft(null, "Link", "https://example.com", null, true))
                .isInstanceOf(InvalidLinkException.class);
        assertThatThrownBy(() -> new LinkDraft(Platform.OTHER, " ", "https://example.com", null, true))
                .isInstanceOf(InvalidLinkException.class);
        assertThatThrownBy(() -> new LinkDraft(Platform.OTHER, "x".repeat(61), "https://example.com", null, true))
                .isInstanceOf(InvalidLinkException.class);
        assertThatThrownBy(() -> new LinkDraft(Platform.OTHER, "Link", "https://example.com", "d".repeat(161), true))
                .isInstanceOf(InvalidLinkException.class);
    }
}
