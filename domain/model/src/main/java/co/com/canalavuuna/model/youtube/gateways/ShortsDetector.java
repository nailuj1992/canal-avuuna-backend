package co.com.canalavuuna.model.youtube.gateways;

import java.util.Optional;

/** Decide si un video es un Short. La API de datos no lo dice: hay que preguntarle a youtube.com. */
public interface ShortsDetector {

    /** true/false si YouTube lo confirmo; vacio si no se pudo saber (error de red, respuesta inesperada). */
    Optional<Boolean> isShort(String videoId);
}
