package co.com.canalavuuna.api.rest.share;

import tools.jackson.databind.JsonNode;

/** Extracto y primera imagen de un capitulo (JSON de Tiptap), para la vista previa al compartir. */
record ChapterPreview(String excerpt, String imageUrl) {

    static final int MAX_EXCERPT = 200;

    static ChapterPreview of(JsonNode doc) {
        StringBuilder text = new StringBuilder();
        String[] image = {null};
        walk(doc, text, image);
        return new ChapterPreview(cut(text.toString().replaceAll("\\s+", " ").strip()), image[0]);
    }

    private static void walk(JsonNode node, StringBuilder text, String[] image) {
        String type = node.path("type").asString("");
        if ("text".equals(type)) {
            text.append(node.path("text").asString(""));
            return;
        }
        if ("image".equals(type) && image[0] == null) {
            image[0] = node.path("attrs").path("src").asString(null);
            return;
        }
        for (JsonNode child : node.path("content")) {
            if (text.length() > MAX_EXCERPT * 2) {
                return;
            }
            walk(child, text, image);
        }
        // Separa bloques: "fin de parrafo.Comienzo" -> "fin de parrafo. Comienzo".
        text.append(' ');
    }

    /** Corta en el ultimo espacio antes del limite y añade "…". */
    static String cut(String text) {
        if (text.length() <= MAX_EXCERPT) {
            return text;
        }
        int end = text.lastIndexOf(' ', MAX_EXCERPT);
        return text.substring(0, end > MAX_EXCERPT / 2 ? end : MAX_EXCERPT).strip() + "…";
    }
}
