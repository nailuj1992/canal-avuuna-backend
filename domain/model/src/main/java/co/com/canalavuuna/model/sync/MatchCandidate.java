package co.com.canalavuuna.model.sync;

import java.util.UUID;

/**
 * Un elemento de la web que podria corresponder a uno del documento.
 *
 * @param score             puntuacion combinada (0..1)
 * @param contentSimilarity parecido del texto (0..1)
 * @param titleSimilarity   parecido del titulo normalizado (0..1)
 * @param numberMatches     el numero (de capitulo o libro) coincide
 * @param reason            por que es candidato o por que es dudoso (codigo)
 */
public record MatchCandidate(UUID targetId, String title, UUID bookId, String bookTitle, double score,
                             double contentSimilarity, double titleSimilarity, boolean numberMatches, String reason) {
}
