package co.com.canalavuuna.model.sync;

import java.util.List;

/**
 * Un bloque del manuscrito intermedio. Lo produce el extractor del navegador; el back lo valida de nuevo
 * ({@link ManuscriptLimits#check}) y nunca confia en el.
 *
 * @param seq             orden global en el documento (0, 1, 2... sin huecos ni repeticiones)
 * @param styleId         id del estilo del parrafo en el documento (DOCX), o null
 * @param styleName       nombre visible del estilo ("Titulo 1", "Heading 2"...), o null
 * @param outlineLevel    nivel de esquema (0 = titulo principal), o null si el parrafo no es un titulo
 * @param align           "left", "center", "right" o "justify"; null = sin indicar
 * @param relativeSize    tamaño de letra respecto al cuerpo del documento (1.0 = igual), o null
 * @param pageBreakBefore el bloque empieza en una pagina (o seccion) nueva
 * @param quote           el parrafo es una cita (estilo de cita o sangria a ambos lados)
 * @param imageSha256     huella (hex) de la imagen de un bloque {@link BlockType#IMAGE}
 * @param imageAlt        texto alternativo de la imagen, o null
 * @param page            pagina de origen (PDF), o null
 * @param anchor          identificador persistente que el documento pone en este parrafo (marcador "ca-uuid" de Word),
 *                        o null
 * @param warnings        problemas que el extractor encontro en este bloque (codigos)
 */
public record ManuscriptBlock(int seq, BlockType type, List<ManuscriptRun> runs, String styleId, String styleName,
                              Integer outlineLevel, String align, Double relativeSize, boolean pageBreakBefore,
                              boolean quote, ListInfo list, String imageSha256, String imageAlt, Integer page,
                              String anchor, List<String> warnings) {

    public ManuscriptBlock {
        runs = runs == null ? List.of() : List.copyOf(runs);
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
    }

    /** Parrafo simple (para pruebas y para convertir texto). */
    public static ManuscriptBlock paragraph(int seq, String text) {
        return new ManuscriptBlock(seq, BlockType.PARAGRAPH, List.of(ManuscriptRun.plain(text)), null, null, null,
                null, null, false, false, null, null, null, null, null, List.of());
    }

    /** El texto completo del bloque, sin formato. */
    public String text() {
        if (runs.size() == 1) {
            return runs.getFirst().text();
        }
        StringBuilder sb = new StringBuilder();
        runs.forEach(r -> sb.append(r.text()));
        return sb.toString();
    }

    /** Si el texto con algo escrito va completamente en negrita. */
    public boolean allBold() {
        boolean any = false;
        for (ManuscriptRun run : runs) {
            if (!run.text().isBlank()) {
                if (!run.bold()) {
                    return false;
                }
                any = true;
            }
        }
        return any;
    }

    public boolean isTextual() {
        return type == BlockType.PARAGRAPH || type == BlockType.LIST_ITEM;
    }
}
