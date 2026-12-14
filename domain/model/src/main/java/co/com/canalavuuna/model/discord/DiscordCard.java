package co.com.canalavuuna.model.discord;

import java.time.Instant;
import java.util.List;

/**
 * Tarjeta (embed de Discord) y boton de enlace que acompañan al texto de un anuncio. Los valores son texto plano: Discord
 * no interpreta menciones dentro de un embed.
 *
 * @param authorName    linea de arriba ("X esta en directo en Twitch").
 * @param authorIconUrl imagen junto al autor (https); null sin imagen.
 * @param title         titulo, enlazado a {@code url}.
 * @param fields        datos cortos en columnas (nombre y valor).
 * @param imageUrl      imagen grande (https); null sin imagen.
 * @param footer        texto del pie; null sin pie.
 * @param timestamp     hora del pie (Discord la muestra en la zona de cada lector); null sin hora.
 * @param color         color de la barra lateral (RGB).
 * @param buttonLabel   texto del boton; null sin boton. El boton abre {@code url}.
 */
public record DiscordCard(String authorName, String authorIconUrl, String title, String url, List<Field> fields,
                          String imageUrl, String footer, Instant timestamp, int color, String buttonLabel) {

    /** Limites de Discord para un embed. */
    public static final int MAX_AUTHOR = 256;
    public static final int MAX_TITLE = 256;
    public static final int MAX_FIELD_NAME = 256;
    public static final int MAX_FIELD_VALUE = 1024;
    public static final int MAX_FOOTER = 2048;
    public static final int MAX_BUTTON_LABEL = 80;

    public DiscordCard {
        fields = fields == null ? List.of() : fields.stream().filter(f -> f.value() != null && !f.value().isBlank())
                .toList();
        authorName = cut(authorName, MAX_AUTHOR);
        title = cut(title, MAX_TITLE);
        footer = cut(footer, MAX_FOOTER);
        buttonLabel = cut(buttonLabel, MAX_BUTTON_LABEL);
    }

    public record Field(String name, String value, boolean inline) {
        public Field {
            name = cut(name, MAX_FIELD_NAME);
            value = cut(value, MAX_FIELD_VALUE);
        }
    }

    private static String cut(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.strip();
        return text.length() > max ? text.substring(0, max - 1) + "…" : text;
    }
}
