package co.com.canalavuuna.model.twitch.clip;

import java.time.Instant;
import java.util.regex.Pattern;

/**
 * Un clip del canal de Twitch. Los crea cualquier espectador: {@code hidden} lo oculta del sitio publico (se decide
 * en el panel y se conserva aunque el clip desaparezca y vuelva en otra sincronizacion).
 *
 * @param thumbnailUrl https de Twitch, o null.
 */
public record TwitchClip(String id, String title, String creatorName, long viewCount, double durationSeconds,
                         Instant createdAt, String thumbnailUrl, boolean hidden) {

    /** Ids (slugs) de clip: letras, numeros, guion y guion bajo. */
    private static final Pattern ID = Pattern.compile("^[A-Za-z0-9_-]{1,100}$");

    public static boolean isValidId(String id) {
        return id != null && ID.matcher(id).matches();
    }

    public String url() {
        return "https://clips.twitch.tv/" + id;
    }
}
