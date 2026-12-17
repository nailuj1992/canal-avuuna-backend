package co.com.canalavuuna.model.sync;

/** Tipo de bloque del manuscrito intermedio (lo mismo venga de DOCX, PDF u otro formato). */
public enum BlockType {
    /** Parrafo de texto (tambien los titulos: el detector decide cuales son capitulos). */
    PARAGRAPH,
    /** Elemento de una lista ({@link ListInfo}). */
    LIST_ITEM,
    /** Imagen ya enviada aparte ({@link ManuscriptBlock#imageSha256()}). */
    IMAGE,
    /** Salto de pagina o de seccion sin texto. */
    PAGE_BREAK,
    /** Separador de escena explicito (p. ej. una linea horizontal). */
    SCENE_BREAK,
    /** Algo que el extractor encontro pero no puede convertir (tabla, cuadro de texto...): solo deja un aviso. */
    UNSUPPORTED
}
