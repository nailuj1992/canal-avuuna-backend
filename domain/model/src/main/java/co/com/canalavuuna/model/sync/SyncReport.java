package co.com.canalavuuna.model.sync;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Informe final de una sincronizacion aplicada. */
public record SyncReport(UUID storyId, boolean storyCreated, int booksCreated, int booksRenamed,
                         int chaptersCreated, int chaptersUpdated, int unchanged, int excluded, int absent,
                         int imagesUploaded, List<ReportLine> lines, Instant appliedAt) {

    public SyncReport {
        lines = lines == null ? List.of() : List.copyOf(lines);
    }
}
