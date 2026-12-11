package co.com.canalavuuna.api.rest;

import co.com.canalavuuna.model.messages.MessagesEnum;
import org.springframework.context.i18n.LocaleContextHolder;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Properties;

/**
 * Mensajes de la API segun el idioma de la peticion (cabecera Accept-Language). El ingles es el idioma por defecto y
 * vive en {@link MessagesEnum}; el español esta en {@code messages_es.properties}, con el codigo de operacion como
 * clave. Cualquier otro idioma recibe ingles.
 */
public final class Messages {

    private static final Properties SPANISH = loadSpanish();

    private Messages() {
    }

    /** Mensaje de {@code message} en el idioma de la peticion en curso. */
    public static String of(MessagesEnum message) {
        return of(message, LocaleContextHolder.getLocale());
    }

    public static String of(MessagesEnum message, Locale locale) {
        if (isSpanish(locale)) {
            return SPANISH.getProperty(message.getOperationCode(), message.getMessage());
        }
        return message.getMessage();
    }

    /** Español si el idioma es "es" (con o sin region); todo lo demas se trata como ingles. */
    public static boolean isSpanish(Locale locale) {
        return locale != null && "es".equalsIgnoreCase(locale.getLanguage());
    }

    /** ¿Tiene {@code message} traduccion al español? (lo exige una prueba para cada entrada del catalogo). */
    public static boolean hasSpanish(MessagesEnum message) {
        return SPANISH.containsKey(message.getOperationCode());
    }

    private static Properties loadSpanish() {
        Properties properties = new Properties();
        try (InputStream in = Messages.class.getResourceAsStream("/messages_es.properties")) {
            if (in != null) {
                properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not load messages_es.properties", e);
        }
        return properties;
    }
}
