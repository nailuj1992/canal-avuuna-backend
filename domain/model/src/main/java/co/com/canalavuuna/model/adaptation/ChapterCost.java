package co.com.canalavuuna.model.adaptation;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Consumo de IA de la adaptacion de un capitulo (todas sus generaciones, tambien las fallidas: tambien cuestan).
 *
 * @param words      palabras actuales del original
 * @param adapted    tiene version vigente (aprobada) en ese idioma
 * @param lastModel  modelo de la ultima generacion (null si no hubo ninguna)
 */
public record ChapterCost(UUID chapterId, String bookTitle, String chapterTitle, int words, boolean adapted,
                          int generations, int succeeded, long inputTokens, long outputTokens, BigDecimal cost,
                          String lastModel) {
}
