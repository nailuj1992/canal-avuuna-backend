package co.com.canalavuuna.model.adaptation;

/**
 * Un titulo (y descripcion) para mostrar en un idioma: la traduccion publicada o, si no la hay, el original español.
 * {@code locale} dice cual de los dos es (el lector ve, por ejemplo, que un capitulo aun no esta traducido).
 */
public record LocalizedText(String title, String description, String locale) {
}
