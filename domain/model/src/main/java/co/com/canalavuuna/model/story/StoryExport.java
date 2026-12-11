package co.com.canalavuuna.model.story;

import java.util.List;

/** Un relato completo, con el texto de todos sus capitulos (tambien borradores), en orden de lectura. */
public record StoryExport(Story story, List<Part> parts) {

    public record Part(Book book, List<Chapter> chapters) {
    }
}
