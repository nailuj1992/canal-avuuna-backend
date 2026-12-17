package co.com.canalavuuna.model.sync;

import java.util.Set;

/**
 * Lo que la sincronizacion necesita de un texto guardado.
 *
 * @param canonical forma normalizada del documento: dos textos que se ven igual tienen la misma
 */
public record ContentFacts(String canonical, String plainText, int wordCount, Set<String> imageSources) {
}
