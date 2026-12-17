package co.com.canalavuuna.model.sync;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Resultado de analizar el documento y compararlo con la web.
 *
 * @param baseRevision revision del relato al analizar (null si el relato es nuevo)
 * @param orderDiffers el orden del documento no coincide con el de la web (la reorganizacion llega en otra version)
 */
public record SyncAnalysis(UUID storyId, Long baseRevision, DetectedOutline outline, List<SyncItem> items,
                           SyncSummary summary, boolean orderDiffers, List<SyncNotice> notices, Instant analyzedAt) {

    public SyncAnalysis {
        items = items == null ? List.of() : List.copyOf(items);
        notices = notices == null ? List.of() : List.copyOf(notices);
    }
}
