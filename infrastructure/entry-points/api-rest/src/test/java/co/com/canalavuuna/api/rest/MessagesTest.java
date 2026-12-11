package co.com.canalavuuna.api.rest;

import co.com.canalavuuna.model.messages.MessagesEnum;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class MessagesTest {

    @Test
    void everyCatalogMessageHasASpanishTranslation() {
        assertThat(Arrays.stream(MessagesEnum.values()).filter(m -> !Messages.hasSpanish(m)).toList()).isEmpty();
    }

    @Test
    void operationCodesAreUnique() {
        assertThat(Arrays.stream(MessagesEnum.values()).map(MessagesEnum::getOperationCode).distinct().count())
                .isEqualTo(MessagesEnum.values().length);
    }

    @Test
    void spanishKeepsAccentsAndEnglishIsTheDefault() {
        assertThat(Messages.of(MessagesEnum.LOGOUT_OK, Locale.forLanguageTag("es-CO"))).isEqualTo("Sesión cerrada");
        assertThat(Messages.of(MessagesEnum.LOGOUT_OK, Locale.FRENCH)).isEqualTo("Session closed");
    }
}
