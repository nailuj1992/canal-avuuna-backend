package co.com.canalavuuna.model.adaptation;

import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;

import java.util.List;
import java.util.Locale;

/**
 * Idiomas de las adaptaciones. El original es siempre el español ({@link #SOURCE}); los destinos admitidos se amplian
 * aqui (y en el front) sin tocar el modelo: la tabla guarda el codigo.
 */
public final class AdaptationLocale {

    public static final String SOURCE = "es";
    public static final List<String> TARGETS = List.of("en");

    private AdaptationLocale() {
    }

    /** Codigo normalizado ("en") o {@link AdaptationException#unsupportedLocale()}. */
    public static String target(String value) {
        String code = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
        if (!TARGETS.contains(code)) {
            throw AdaptationException.unsupportedLocale();
        }
        return code;
    }

    /** Nombre del idioma en ingles, para las instrucciones al proveedor de IA. */
    public static String englishName(String code) {
        return Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH);
    }
}
