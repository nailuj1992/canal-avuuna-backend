package co.com.canalavuuna.model.sync;

/**
 * Los dos textos de un capitulo para compararlos en la vista previa: el del documento y el de la web (null si es
 * nuevo). Ambos son documentos del editor (JSON de Tiptap).
 */
public record ChapterComparison(String itemKey, String title, String incoming, String currentTitle, String current) {
}
