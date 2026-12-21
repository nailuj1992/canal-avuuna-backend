package co.com.canalavuuna.model.adaptation;

import java.util.List;

/**
 * Un documento del editor partido en fragmentos traducibles, en orden. {@code signature} resume la estructura (tipos
 * de bloque en orden): dos documentos con la misma firma tienen fragmentos equivalentes uno a uno.
 */
public record SegmentedDocument(List<AdaptationUnit> units, String signature) {

    public SegmentedDocument {
        units = List.copyOf(units);
    }
}
