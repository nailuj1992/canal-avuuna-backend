package co.com.canalavuuna.model.sync;

/** Clasificacion de un elemento al comparar el documento con la web. */
public enum ItemStatus {
    /** No existe en la web: se creara (los capitulos, como borrador). */
    NEW,
    /** Existe y cambia: se actualizara (sin tocar publicacion, anuncios ni orden). */
    MODIFIED,
    /** Existe y es igual: no se hace nada. */
    UNCHANGED,
    /** Existe en la web pero no en el documento: solo se informa, nunca se borra. */
    ABSENT,
    /** No se puede saber con suficiente confianza a que corresponde: lo decide el administrador. */
    CONFLICT
}
