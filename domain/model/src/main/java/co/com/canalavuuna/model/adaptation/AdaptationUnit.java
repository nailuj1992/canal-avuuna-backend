package co.com.canalavuuna.model.adaptation;

/**
 * Un fragmento traducible de un documento: el texto de un parrafo, encabezado o elemento de lista, o el texto
 * alternativo de una imagen. {@code markup} es su texto con un marcado minimo para las marcas ({@code <b> <i> <u> <s>}
 * y {@code <br/>}; {@code & < >} escapados): asi la IA conserva negritas y cursivas sin tocar la estructura.
 *
 * @param id         identificador estable dentro del documento ("u1", "u2"...)
 * @param kind       tipo de bloque
 * @param markup     texto marcado
 * @param sceneStart empieza una escena (tras un separador o un encabezado): punto preferido para cortar bloques
 */
public record AdaptationUnit(String id, Kind kind, String markup, boolean sceneStart) {

    public enum Kind { PARAGRAPH, HEADING, LIST_ITEM, QUOTE, IMAGE_ALT }
}
