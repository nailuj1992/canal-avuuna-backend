package co.com.canalavuuna.model.sync;

import java.util.List;

/**
 * Un capitulo detectado en el documento.
 *
 * @param key            identificador dentro de la sesion ("c12")
 * @param ordinal        posicion dentro de su seccion (1, 2, 3...)
 * @param declaredNumber numero que pone el documento ("Capitulo 7" -> 7), o null
 * @param title          titulo detectado (o "Capitulo N" si el documento no trae titulo)
 * @param headingSeq     bloque del encabezado (null si es el texto de un prologo o epilogo sin capitulos)
 * @param fromSeq        primer bloque del texto
 * @param toSeq          ultimo bloque del texto (incluido); menor que {@code fromSeq} si no tiene texto
 * @param anchor         identificador persistente que trae el documento (marcador "ca-uuid"), o null
 * @param confidence     confianza de la deteccion del encabezado (0..1)
 */
public record DetectedChapter(String key, int ordinal, Integer declaredNumber, String title, Integer headingSeq,
                              int fromSeq, int toSeq, String anchor, double confidence, List<SyncNotice> notices) {

    public DetectedChapter {
        notices = notices == null ? List.of() : List.copyOf(notices);
    }
}
