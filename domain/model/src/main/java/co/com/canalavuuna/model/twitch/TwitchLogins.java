package co.com.canalavuuna.model.twitch;

import co.com.canalavuuna.model.twitch.exceptions.InvalidTwitchLoginException;

import java.util.Locale;
import java.util.regex.Pattern;

/** Nombres de canal de Twitch, como aparecen en twitch.tv/nombre. */
public final class TwitchLogins {

    private static final Pattern LOGIN = Pattern.compile("^[a-z0-9_]{3,25}$");

    private TwitchLogins() {
    }

    /** En minusculas y sin espacios alrededor; lanza {@link InvalidTwitchLoginException} si no es valido. */
    public static String normalize(String login) {
        String normalized = login == null ? "" : login.strip().toLowerCase(Locale.ROOT);
        if (!LOGIN.matcher(normalized).matches()) {
            throw new InvalidTwitchLoginException();
        }
        return normalized;
    }
}
