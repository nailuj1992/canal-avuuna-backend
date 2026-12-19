package co.com.canalavuuna.model.story;

import co.com.canalavuuna.model.discord.Announcement;
import co.com.canalavuuna.model.discord.MessageKind;

import java.util.List;
import java.util.Map;

/**
 * Varios capitulos del mismo libro que salieron a la vez, en orden de lectura, para anunciarlos en un solo mensaje.
 * {@code url}: el enlace para compartir del primero.
 */
public record ChapterBatchRelease(String storyTitle, String bookTitle, List<String> chapterTitles, String url)
        implements Announcement {

    public ChapterBatchRelease {
        chapterTitles = List.copyOf(chapterTitles);
    }

    @Override
    public MessageKind kind() {
        return MessageKind.CHAPTER_BATCH;
    }

    @Override
    public Map<String, String> variables() {
        // Un titulo no puede romper la lista: cada uno va en su linea.
        String list = String.join("\n", chapterTitles.stream().map(t -> t.replace('\n', ' ')).toList());
        return Map.of("relato", storyTitle, "libro", bookTitle, "cantidad", String.valueOf(chapterTitles.size()),
                MessageKind.CHAPTER_LIST, list, MessageKind.LINK, url);
    }
}
