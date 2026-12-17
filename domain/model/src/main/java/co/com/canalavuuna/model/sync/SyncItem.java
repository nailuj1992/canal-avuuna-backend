package co.com.canalavuuna.model.sync;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Un elemento de la comparacion: un libro o capitulo del documento (con su pareja en la web, si la hay) o uno de la web
 * que el documento no trae ({@link ItemStatus#ABSENT}).
 *
 * @param key          identificador dentro de la sesion: el de la seccion o capitulo detectado, o "a-uuid" para ausentes
 * @param parentKey    para capitulos, el {@code key} de su libro
 * @param title        titulo en el documento (o en la web, para ausentes)
 * @param ordinal      posicion en el documento dentro de su libro (capitulos) o numero de libro
 * @param target*      su pareja en la web (null si es nuevo o conflicto sin resolver)
 * @param publication  estado de publicacion de la pareja: DRAFT, SCHEDULED o PUBLISHED (solo informativo)
 * @param included     se aplicara (los conflictos y los elementos con errores nunca se incluyen)
 * @param updateSlug   el administrador pidio cambiar tambien la URL (capitulos renombrados)
 */
public record SyncItem(String key, ItemKind kind, ItemStatus status, String parentKey, String title, Integer ordinal,
                       UUID targetId, String targetTitle, UUID targetBookId, Integer targetVersion,
                       Instant targetUpdatedAt, String publication, List<MatchCandidate> candidates, boolean included,
                       boolean updateSlug, SyncChanges changes, List<SyncNotice> notices) {

    public SyncItem {
        candidates = candidates == null ? List.of() : List.copyOf(candidates);
        notices = notices == null ? List.of() : List.copyOf(notices);
    }

    public boolean hasErrors() {
        return notices.stream().anyMatch(n -> n.level() == NoticeLevel.ERROR);
    }
}
