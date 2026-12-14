package co.com.canalavuuna.model.twitch;

import co.com.canalavuuna.model.discord.Announcement;
import co.com.canalavuuna.model.discord.DiscordCard;
import co.com.canalavuuna.model.discord.MessageKind;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Un directo que acaba de empezar en Twitch. Se anuncia con el texto del panel y una tarjeta: foto y nombre del canal,
 * titulo enlazado, categoria, espectadores, captura del directo y un boton "Ver directo".
 *
 * @param title        titulo del directo; null si Twitch aun no lo da.
 * @param gameName     categoria; null si no hay.
 * @param avatarUrl    foto del canal; null si no se pudo obtener.
 * @param viewerCount  espectadores al anunciar; null si no se sabe.
 * @param thumbnailUrl captura del directo; null si no hay.
 * @param startedAt    cuando empezo; null si no se sabe.
 */
public record TwitchLive(String streamId, String login, String displayName, String title, String gameName,
                         String avatarUrl, Long viewerCount, String thumbnailUrl, Instant startedAt)
        implements Announcement {

    /** Morado de Twitch, para la barra de la tarjeta. */
    public static final int TWITCH_PURPLE = 0x9146FF;

    public TwitchLive(String streamId, String login, String displayName, String title, String gameName) {
        this(streamId, login, displayName, title, gameName, null, null, null, null);
    }

    /** Con los datos del directo en curso (titulo, categoria, espectadores, captura) y la foto del canal. */
    public static TwitchLive of(String streamId, String login, String displayName, TwitchStream stream,
                                String avatarUrl) {
        return stream == null
                ? new TwitchLive(streamId, login, displayName, null, null, avatarUrl, null, null, null)
                : new TwitchLive(streamId, login, displayName, stream.title(), stream.gameName(), avatarUrl,
                stream.viewerCount(), stream.thumbnailUrl(), stream.startedAt());
    }

    public String channelUrl() {
        return "https://www.twitch.tv/" + login;
    }

    public String channelName() {
        return displayName == null || displayName.isBlank() ? login : displayName;
    }

    @Override
    public MessageKind kind() {
        return MessageKind.LIVE;
    }

    @Override
    public Map<String, String> variables() {
        Map<String, String> values = new HashMap<>();
        values.put("canal", channelName());
        values.put("titulo", title == null ? "" : title);
        values.put("juego", gameName == null ? "" : gameName);
        values.put(MessageKind.LINK, channelUrl());
        return values;
    }

    @Override
    public Optional<DiscordCard> card() {
        List<DiscordCard.Field> fields = new ArrayList<>();
        fields.add(new DiscordCard.Field("Categoría", gameName, true));
        fields.add(new DiscordCard.Field("Espectadores", viewerCount == null ? null : String.valueOf(viewerCount),
                true));
        return Optional.of(new DiscordCard(channelName() + " está en directo en Twitch", avatarUrl,
                title == null || title.isBlank() ? "Directo en Twitch" : title, channelUrl(), fields, thumbnailUrl,
                "Twitch", startedAt, TWITCH_PURPLE, "Ver directo"));
    }
}
