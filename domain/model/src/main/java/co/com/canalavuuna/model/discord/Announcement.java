package co.com.canalavuuna.model.discord;

import java.util.Map;

/** Algo que se anuncia en Discord, con los valores de las variables de la plantilla de su tipo. */
public interface Announcement {

    MessageKind kind();

    /** Valores sin escapar (la plantilla los escapa). Un valor vacio o ausente deja la variable vacia. */
    Map<String, String> variables();
}
