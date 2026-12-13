package co.com.canalavuuna.model.twitch;

import co.com.canalavuuna.model.discord.Announcement;
import co.com.canalavuuna.model.discord.MessageKind;

import java.util.HashMap;
import java.util.Map;

/**
 * Un directo que acaba de empezar en Twitch.
 *
 * @param title    titulo del directo; null si Twitch aun no lo da.
 * @param gameName categoria; null si no hay.
 */
public record TwitchLive(String streamId, String login, String displayName, String title, String gameName)
        implements Announcement {

    public String channelUrl() {
        return "https://www.twitch.tv/" + login;
    }

    @Override
    public MessageKind kind() {
        return MessageKind.LIVE;
    }

    @Override
    public Map<String, String> variables() {
        Map<String, String> values = new HashMap<>();
        values.put("canal", displayName == null || displayName.isBlank() ? login : displayName);
        values.put("titulo", title == null ? "" : title);
        values.put("juego", gameName == null ? "" : gameName);
        values.put(MessageKind.LINK, channelUrl());
        return values;
    }
}
