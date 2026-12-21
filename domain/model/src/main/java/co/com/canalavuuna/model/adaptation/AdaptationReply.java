package co.com.canalavuuna.model.adaptation;

import java.util.Map;

/** Respuesta ya validada de la IA: titulo adaptado (si se pidio) y cada fragmento marcado por id. */
public record AdaptationReply(String title, Map<String, String> units) {

    public AdaptationReply {
        units = Map.copyOf(units);
    }
}
