package co.com.canalavuuna.model.adaptation;

/**
 * Estado de una version editorial. Transiciones: PROPOSED -> APPROVED | DISCARDED | SUPERSEDED. Una version aprobada
 * no cambia nunca (para corregirla se crea un borrador nuevo a partir de ella).
 */
public enum RevisionStatus {
    /** Propuesta (de la IA o borrador manual) pendiente de revision: editable. */
    PROPOSED,
    /** Aprobada por el administrador: fue (o es) la version vigente. Inmutable. */
    APPROVED,
    /** Descartada por el administrador. Se conserva en el historial. */
    DISCARDED,
    /** Otra propuesta basada en un original igual o mas reciente se aprobo antes. Se conserva en el historial. */
    SUPERSEDED
}
