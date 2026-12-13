package co.com.canalavuuna.model.youtube;

import co.com.canalavuuna.model.discord.Announcement;
import co.com.canalavuuna.model.discord.MessageKind;

import java.util.Map;

/**
 * Un video del canal que se puede ver desde ya: subido ({@link MessageKind#VIDEO} o {@link MessageKind#SHORT}) o un
 * estreno que acaba de empezar ({@link MessageKind#PREMIERE}).
 */
public record VideoRelease(String videoId, String title, MessageKind kind) implements Announcement {

    public VideoRelease {
        if (kind != MessageKind.VIDEO && kind != MessageKind.SHORT && kind != MessageKind.PREMIERE) {
            throw new IllegalArgumentException("Not a YouTube message kind: " + kind);
        }
    }

    /** youtu.be y /shorts/ son los enlaces que Discord despliega con el reproductor. */
    public String url() {
        return kind == MessageKind.SHORT ? "https://www.youtube.com/shorts/" + videoId : "https://youtu.be/" + videoId;
    }

    @Override
    public Map<String, String> variables() {
        return Map.of("titulo", title, MessageKind.LINK, url());
    }
}
