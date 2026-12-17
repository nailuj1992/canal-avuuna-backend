package co.com.canalavuuna.model.sync;

import java.util.UUID;

/**
 * Que se hizo con un elemento al aplicar: CREATED, UPDATED, RENAMED, UNCHANGED, EXCLUDED o ABSENT.
 *
 * @param targetId   el libro o capitulo de la web (tambien el creado)
 * @param moved      cambio de posicion por el orden del documento (null en informes anteriores)
 * @param headingSeq parrafo del encabezado en el documento (para poner ahi el marcador del capitulo), o null
 */
public record ReportLine(String itemKey, ItemKind kind, String action, String title, UUID targetId, String detail,
                         Boolean moved, Integer headingSeq) {

    public ReportLine {
        moved = Boolean.TRUE.equals(moved);
    }
}
