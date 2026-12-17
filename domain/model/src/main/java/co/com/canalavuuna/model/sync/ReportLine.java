package co.com.canalavuuna.model.sync;

import java.util.UUID;

/** Que se hizo con un elemento al aplicar: CREATED, UPDATED, RENAMED, UNCHANGED, EXCLUDED o ABSENT. */
public record ReportLine(String itemKey, ItemKind kind, String action, String title, UUID targetId, String detail) {
}
