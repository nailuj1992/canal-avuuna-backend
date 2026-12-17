package co.com.canalavuuna.model.sync;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Resultado de analizar el documento y compararlo con la web.
 *
 * @param baseRevision revision del relato al analizar (null si el relato es nuevo)
 * @param orderDiffers el orden del documento no coincide con el de la web (ver {@code reorder})
 * @param reorder      los cambios de orden que propone el documento; solo se aplican si el administrador los acepta
 */
public record SyncAnalysis(UUID storyId, Long baseRevision, DetectedOutline outline, List<SyncItem> items,
                           SyncSummary summary, boolean orderDiffers, List<SyncNotice> notices, Instant analyzedAt,
                           List<OrderChange> reorder) {

    public SyncAnalysis {
        items = items == null ? List.of() : List.copyOf(items);
        notices = notices == null ? List.of() : List.copyOf(notices);
        reorder = reorder == null ? List.of() : List.copyOf(reorder);
    }
}
