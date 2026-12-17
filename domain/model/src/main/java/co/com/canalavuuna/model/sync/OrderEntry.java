package co.com.canalavuuna.model.sync;

import java.util.UUID;

/**
 * Un libro o capitulo dentro de un orden propuesto.
 *
 * @param id      el de la web (null si se crea con esta sincronizacion)
 * @param itemKey el elemento de la comparacion (null si el documento no lo trae: conserva su lugar)
 */
public record OrderEntry(UUID id, String itemKey, String title) {
}
