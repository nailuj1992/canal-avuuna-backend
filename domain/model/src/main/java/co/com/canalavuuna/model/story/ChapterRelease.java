package co.com.canalavuuna.model.story;

import co.com.canalavuuna.model.discord.Announcement;
import co.com.canalavuuna.model.discord.MessageKind;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Un capitulo que ya salio al publico, con lo necesario para anunciarlo. {@code url}: su enlace para compartir. */
public record ChapterRelease(UUID chapterId, String storyTitle, String bookTitle, String chapterTitle, String url,
                             Instant publishAt) implements Announcement {

    @Override
    public MessageKind kind() {
        return MessageKind.CHAPTER;
    }

    @Override
    public Map<String, String> variables() {
        return Map.of("relato", storyTitle, "libro", bookTitle, "capitulo", chapterTitle, MessageKind.LINK, url);
    }
}
