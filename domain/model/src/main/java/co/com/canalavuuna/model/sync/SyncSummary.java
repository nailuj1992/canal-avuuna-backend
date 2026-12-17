package co.com.canalavuuna.model.sync;

import java.util.List;

/** Cuentas de la comparacion para la cabecera de la vista previa. */
public record SyncSummary(int books, int chapters, int created, int modified, int unchanged, int absent,
                          int conflicts, int withErrors, int included) {

    public static SyncSummary of(DetectedOutline outline, List<SyncItem> items) {
        int created = 0;
        int modified = 0;
        int unchanged = 0;
        int absent = 0;
        int conflicts = 0;
        int errors = 0;
        int included = 0;
        for (SyncItem item : items) {
            switch (item.status()) {
                case NEW -> created++;
                case MODIFIED -> modified++;
                case UNCHANGED -> unchanged++;
                case ABSENT -> absent++;
                case CONFLICT -> conflicts++;
            }
            if (item.hasErrors()) {
                errors++;
            }
            if (item.included()) {
                included++;
            }
        }
        return new SyncSummary(outline.sections().size(), outline.chapterCount(), created, modified, unchanged,
                absent, conflicts, errors, included);
    }

    /** Se puede aplicar: hay algo incluido y ningun conflicto ni error queda incluido. */
    public boolean hasChanges() {
        return included > 0;
    }
}
