package co.com.canalavuuna.model.adaptation;

import java.util.List;

/**
 * Lo que se envia a la IA en una llamada: un bloque de fragmentos consecutivos (escenas o parrafos enteros) y su
 * contexto narrativo.
 *
 * @param storyTitle            relato (saga)
 * @param bookTitle             libro
 * @param chapterTitle          titulo original del capitulo; null si no hay que adaptarlo en esta llamada
 * @param units                 fragmentos a adaptar, en orden
 * @param precedingOriginal     fragmentos anteriores del original (texto plano), para la continuidad
 * @param precedingAdapted      los mismos ya adaptados (si los hay), para mantener el estilo y las decisiones
 * @param previousChapterEnding final del capitulo anterior ya adaptado (texto plano), o vacio
 */
public record AdaptationBatch(String storyTitle, String bookTitle, String chapterTitle, List<AdaptationUnit> units,
                              List<String> precedingOriginal, List<String> precedingAdapted,
                              List<String> previousChapterEnding) {

    public AdaptationBatch {
        units = List.copyOf(units);
        precedingOriginal = List.copyOf(precedingOriginal);
        precedingAdapted = List.copyOf(precedingAdapted);
        previousChapterEnding = List.copyOf(previousChapterEnding);
    }
}
