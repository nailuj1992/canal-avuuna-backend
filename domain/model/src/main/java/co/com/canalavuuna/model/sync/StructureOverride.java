package co.com.canalavuuna.model.sync;

/** Correccion del administrador: el bloque {@code seq} es (o no es) el comienzo de un capitulo. */
public record StructureOverride(int seq, StructureRole role) {
}
