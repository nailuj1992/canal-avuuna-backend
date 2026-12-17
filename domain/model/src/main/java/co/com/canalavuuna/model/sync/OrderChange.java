package co.com.canalavuuna.model.sync;

import java.util.List;
import java.util.UUID;

/**
 * Un cambio de orden que propone el documento: los libros de un relato ({@code kind} BOOK, solo los libros normales:
 * el prologo y el epilogo no se mueven) o los capitulos de un libro ({@code kind} CHAPTER). Solo se aplica si el
 * administrador lo acepta de forma expresa.
 *
 * @param parentKey el libro del documento (null para los libros)
 * @param parentId  el libro de la web (o el relato, para los libros)
 * @param current   el orden actual (sin lo que se crea)
 * @param proposed  el orden del documento: lo que el documento no trae, o el administrador excluyo, conserva su lugar;
 *                  lo nuevo va junto a lo que lo rodea en el documento
 */
public record OrderChange(ItemKind kind, String parentKey, UUID parentId, String parentTitle,
                          List<OrderEntry> current, List<OrderEntry> proposed) {

    public OrderChange {
        current = List.copyOf(current);
        proposed = List.copyOf(proposed);
    }
}
