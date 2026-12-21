package co.com.canalavuuna.model.adaptation;

import java.util.List;

/** Estado del servicio de adaptaciones para el panel (nunca incluye claves). */
public record AdaptationServiceInfo(boolean configured, String provider, String model, String sourceLocale,
                                    List<String> targetLocales, int maxGenerationsPerDay, boolean pricesConfigured) {
}
