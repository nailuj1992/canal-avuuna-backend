package co.com.canalavuuna.api.rest.story;

import co.com.canalavuuna.model.story.exceptions.InvalidStoryException;
import tools.jackson.databind.JsonNode;

import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Valida el documento del editor (JSON de Tiptap) y cuenta sus palabras. Solo admite los nodos, marcas y atributos que
 * el editor del panel produce: el sitio publico lo convierte a HTML con ese mismo esquema, y un nodo desconocido
 * romperia la pagina. No hay nodos con HTML libre ni enlaces, asi que el contenido no puede inyectar marcado. Las
 * imagenes solo pueden apuntar al almacenamiento propio ({@code imageUrlPrefix}); sin almacenamiento, ninguna.
 */
public final class TiptapDocument {

    private static final Set<String> NODES = Set.of("doc", "paragraph", "text", "heading", "blockquote",
            "bulletList", "orderedList", "listItem", "horizontalRule", "hardBreak", "image");
    private static final Set<String> MARKS = Set.of("bold", "italic", "underline", "strike");
    /** Atributos permitidos por tipo de nodo. */
    private static final Map<String, Set<String>> ATTRS = Map.of(
            "paragraph", Set.of("textAlign"),
            "heading", Set.of("textAlign", "level"),
            "orderedList", Set.of("start", "type"),
            "image", Set.of("src", "alt", "align", "width"));
    private static final Set<String> IMAGE_ALIGNMENTS = Set.of("left", "right", "center", "full");
    /** Tras el prefijo: la ruta que pone el servidor ("chapters/2026/<uuid>.webp"). */
    private static final Pattern IMAGE_PATH = Pattern.compile("[a-z0-9][a-z0-9/._-]{0,200}");
    private static final int MAX_ALT = 300;
    private static final Set<String> ALIGNMENTS = Set.of("left", "center", "right", "justify");
    private static final int MAX_DEPTH = 20;
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+(?:['’\\-][\\p{L}\\p{N}]+)*");

    private TiptapDocument() {
    }

    /** Cantidad de palabras del documento; lanza {@link InvalidStoryException} si no es un documento valido. */
    public static int validateAndCountWords(JsonNode document, String imageUrlPrefix) {
        if (document == null || !document.isObject() || !"doc".equals(document.path("type").asString(""))) {
            throw new InvalidStoryException("content must be an editor document");
        }
        return walk(document, 0, imageUrlPrefix);
    }

    private static int walk(JsonNode node, int depth, String imageUrlPrefix) {
        if (depth > MAX_DEPTH || !node.isObject()) {
            throw new InvalidStoryException("content is malformed");
        }
        String type = node.path("type").asString("");
        if (!NODES.contains(type)) {
            throw new InvalidStoryException("unsupported content: " + type);
        }
        checkAttrs(type, node.path("attrs"));
        if ("image".equals(type)) {
            checkImage(node.path("attrs"), imageUrlPrefix);
            return 0;
        }
        int words = 0;
        if ("text".equals(type)) {
            checkMarks(node.path("marks"));
            Matcher matcher = WORD.matcher(node.path("text").asString(""));
            while (matcher.find()) {
                words++;
            }
            return words;
        }
        JsonNode content = node.path("content");
        if (!content.isMissingNode() && !content.isNull()) {
            if (!content.isArray()) {
                throw new InvalidStoryException("content is malformed");
            }
            for (JsonNode child : content) {
                words += walk(child, depth + 1, imageUrlPrefix);
            }
        }
        return words;
    }

    private static void checkAttrs(String type, JsonNode attrs) {
        if (attrs.isMissingNode() || attrs.isNull()) {
            return;
        }
        if (!attrs.isObject()) {
            throw new InvalidStoryException("content is malformed");
        }
        Set<String> allowed = ATTRS.getOrDefault(type, Set.of());
        for (String name : attrs.propertyNames()) {
            JsonNode value = attrs.get(name);
            if (!allowed.contains(name)) {
                throw new InvalidStoryException("unsupported attribute: " + name);
            }
            if ("textAlign".equals(name) && !value.isNull() && !ALIGNMENTS.contains(value.asString(""))) {
                throw new InvalidStoryException("unsupported alignment");
            }
            if ("level".equals(name) && !(value.isInt() && value.asInt() >= 2 && value.asInt() <= 3)) {
                throw new InvalidStoryException("headings must be level 2 or 3");
            }
        }
    }

    private static void checkImage(JsonNode attrs, String prefix) {
        String src = attrs.path("src").isString() ? attrs.path("src").asString() : "";
        if (prefix == null || !src.startsWith(prefix) || !IMAGE_PATH.matcher(src.substring(prefix.length())).matches()
                || src.contains("..")) {
            throw new InvalidStoryException("images must be uploaded from the editor");
        }
        JsonNode alt = attrs.path("alt");
        if (!alt.isMissingNode() && !alt.isNull() && (!alt.isString() || alt.asString().length() > MAX_ALT)) {
            throw new InvalidStoryException("image description must have at most " + MAX_ALT + " characters");
        }
        JsonNode align = attrs.path("align");
        if (!align.isMissingNode() && !align.isNull() && !IMAGE_ALIGNMENTS.contains(align.asString(""))) {
            throw new InvalidStoryException("unsupported image alignment");
        }
        JsonNode width = attrs.path("width");
        if (!width.isMissingNode() && !width.isNull()
                && !(width.isInt() && width.asInt() >= 20 && width.asInt() <= 100)) {
            throw new InvalidStoryException("image width must be between 20 and 100 percent");
        }
    }

    private static void checkMarks(JsonNode marks) {
        if (marks.isMissingNode() || marks.isNull()) {
            return;
        }
        if (!marks.isArray()) {
            throw new InvalidStoryException("content is malformed");
        }
        for (JsonNode mark : marks) {
            if (!MARKS.contains(mark.path("type").asString(""))) {
                throw new InvalidStoryException("unsupported format: " + mark.path("type").asString(""));
            }
        }
    }
}
