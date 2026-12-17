package co.com.canalavuuna.model.sync;

import java.util.List;

/**
 * Prologo, libro o epilogo detectado.
 *
 * @param number numero del libro que pone el documento ("Libro III" -> 3); null en prologo y epilogo
 * @param title  titulo detectado ("Libro III — La caida" -> "La caida"), o null si no trae
 */
public record DetectedSection(String key, SectionKind kind, Integer number, String title, int headingSeq,
                              List<DetectedChapter> chapters, List<SyncNotice> notices) {

    public DetectedSection {
        chapters = chapters == null ? List.of() : List.copyOf(chapters);
        notices = notices == null ? List.of() : List.copyOf(notices);
    }
}
