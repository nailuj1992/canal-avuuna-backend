package co.com.canalavuuna.model.sync;

import java.util.List;

/**
 * La estructura detectada en el documento.
 *
 * @param doubtful encabezados dudosos para que el administrador los confirme
 * @param notices  avisos del documento entero (indice omitido, texto fuera de capitulos, numeracion...)
 */
public record DetectedOutline(List<DetectedSection> sections, List<HeadingCandidate> doubtful,
                              List<SyncNotice> notices) {

    public DetectedOutline {
        sections = sections == null ? List.of() : List.copyOf(sections);
        doubtful = doubtful == null ? List.of() : List.copyOf(doubtful);
        notices = notices == null ? List.of() : List.copyOf(notices);
    }

    public int chapterCount() {
        return sections.stream().mapToInt(s -> s.chapters().size()).sum();
    }
}
