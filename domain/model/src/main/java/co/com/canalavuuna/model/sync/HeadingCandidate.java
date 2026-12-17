package co.com.canalavuuna.model.sync;

/**
 * Un parrafo que parece un encabezado de capitulo pero no reune señales suficientes (o al reves). El administrador
 * puede decir que es ({@link StructureOverride}).
 *
 * @param detectedAs lo que el detector decidio
 * @param reason     por que es dudoso (codigo)
 */
public record HeadingCandidate(int seq, String text, StructureRole detectedAs, String reason, double score) {
}
