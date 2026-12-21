package co.com.canalavuuna.model.adaptation;

import java.util.List;

/**
 * Lo que el panel necesita de una adaptacion: la adaptacion, su version vigente, la publicada, las propuestas
 * pendientes, la ultima generacion y el estado derivado, frente a la version actual del original.
 */
public record AdaptationOverview(ChapterAdaptation adaptation, AdaptationStatus status, int chapterVersion,
                                 AdaptationRevision current, AdaptationRevision published,
                                 List<AdaptationRevision> pending, AdaptationGeneration lastGeneration) {

    /** La version vigente deriva de un original anterior al actual. */
    public boolean outdated() {
        return current != null && current.isBehind(chapterVersion);
    }
}
