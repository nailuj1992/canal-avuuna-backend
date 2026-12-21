package co.com.canalavuuna.model.adaptation;

/** Como tratar un termino del glosario al adaptar. */
public enum GlossaryTreatment {
    /** No traducir: se escribe igual en el idioma de destino. */
    KEEP,
    /** Usar la terminologia oficial del universo (el termino de destino). */
    OFFICIAL,
    /** Nombre propio: no se traduce ni se cambia (salvo que el destino diga otra grafia). */
    PROPER_NOUN,
    /** Traduccion preferida del proyecto. */
    TRANSLATE
}
