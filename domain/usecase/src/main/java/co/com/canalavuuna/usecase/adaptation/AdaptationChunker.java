package co.com.canalavuuna.usecase.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationUnit;

import java.util.ArrayList;
import java.util.List;

/**
 * Parte los fragmentos a adaptar en bloques de unos {@code target} caracteres sin cortar nunca un parrafo. Prefiere
 * cortar al empezar una escena (tras un separador o un encabezado) cuando el bloque ya va por mas de la mitad, para
 * que cada escena llegue entera a la IA siempre que quepa.
 */
final class AdaptationChunker {

    private AdaptationChunker() {
    }

    static List<List<AdaptationUnit>> chunk(List<AdaptationUnit> units, int target) {
        List<List<AdaptationUnit>> chunks = new ArrayList<>();
        List<AdaptationUnit> current = new ArrayList<>();
        int size = 0;
        for (AdaptationUnit unit : units) {
            int length = unit.markup().length();
            boolean full = !current.isEmpty() && size + length > target;
            boolean sceneCut = !current.isEmpty() && unit.sceneStart() && size >= target / 2;
            if (full || sceneCut) {
                chunks.add(current);
                current = new ArrayList<>();
                size = 0;
            }
            current.add(unit);
            size += length;
        }
        if (!current.isEmpty()) {
            chunks.add(current);
        }
        return chunks;
    }
}
