package co.com.canalavuuna.model.sync;

import java.util.List;

/**
 * El texto de un capitulo detectado, ya convertido al formato del editor (JSON de Tiptap) y validado.
 *
 * @param content     el documento; null cuando solo se leyeron sus datos ({@code findDraftFacts})
 * @param contentHash huella de su forma normalizada (dos textos que se ven igual tienen la misma)
 * @param images      URLs de sus imagenes
 */
public record ChapterDraftContent(String key, String title, int wordCount, String content, String plainText,
                                  String contentHash, List<String> images) {

    public ChapterDraftContent {
        images = images == null ? List.of() : List.copyOf(images);
    }
}
