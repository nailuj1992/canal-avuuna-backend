package co.com.canalavuuna.model.adaptation;

import java.util.Map;

/**
 * Respuesta ya validada de la IA: titulo adaptado (si se pidio), cada fragmento valido por id y, por id, los que
 * faltan o no se aceptaron con el motivo ({@code problems}). Con problemas, solo esos fragmentos se vuelven a pedir.
 */
public record AdaptationReply(String title, Map<String, String> units, Map<String, String> problems) {

    public AdaptationReply {
        units = Map.copyOf(units);
        problems = Map.copyOf(problems);
    }

    public AdaptationReply(String title, Map<String, String> units) {
        this(title, units, Map.of());
    }

    public boolean complete() {
        return problems.isEmpty();
    }
}
