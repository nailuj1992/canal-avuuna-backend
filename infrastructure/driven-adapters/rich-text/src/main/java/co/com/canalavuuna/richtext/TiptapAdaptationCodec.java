package co.com.canalavuuna.richtext;

import co.com.canalavuuna.model.adaptation.AdaptationBatch;
import co.com.canalavuuna.model.adaptation.AdaptationReply;
import co.com.canalavuuna.model.adaptation.AdaptationUnit;
import co.com.canalavuuna.model.adaptation.RebuiltDocument;
import co.com.canalavuuna.model.adaptation.SegmentedDocument;
import co.com.canalavuuna.model.adaptation.exceptions.InvalidMarkupException;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationDocumentCodec;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Documentos del editor (Tiptap) para la adaptacion con IA.
 * <p>
 * Segmentar: cada parrafo, encabezado, elemento de lista o cita con texto es un fragmento; el texto alternativo de
 * las imagenes tambien. Las marcas se escriben como un marcado minimo ({@code <b> <i> <u> <s> <br/>}, {@code & < >}
 * escapados) para que la IA las conserve sin ver el JSON.
 * <p>
 * Reconstruir: se recorre el documento ORIGINAL y se sustituye solo el contenido en linea de cada fragmento (y el alt
 * de las imagenes). Estructura, nodos, atributos (alineacion, nivel, imagenes...) salen del original, asi que el
 * resultado es siempre un documento valido para el editor, aunque la IA devuelva cualquier cosa: lo que no cumple el
 * marcado se rechaza ({@link InvalidMarkupException}) y se reintenta.
 */
@Component
public class TiptapAdaptationCodec implements AdaptationDocumentCodec {

    /** Marcas admitidas y su etiqueta (TiptapDocument acepta exactamente estas). */
    private static final Map<String, String> TAG_BY_MARK = new LinkedHashMap<>();
    private static final Map<String, String> MARK_BY_TAG = new HashMap<>();

    static {
        TAG_BY_MARK.put("bold", "b");
        TAG_BY_MARK.put("italic", "i");
        TAG_BY_MARK.put("underline", "u");
        TAG_BY_MARK.put("strike", "s");
        TAG_BY_MARK.forEach((mark, tag) -> MARK_BY_TAG.put(tag, mark));
    }

    private static final Pattern TAG = Pattern.compile("<(/?)([a-z]+)\\s*(/?)>");
    // Cuantificadores posesivos: mismo resultado (letras y separadores no se solapan) sin retroceso.
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]++(?:['’\\-][\\p{L}\\p{N}]++)*+");
    private static final String FENCE = "```";
    private static final String CONTENT = "content";
    private static final String UNITS = "units";
    /** Un fragmento adaptado mucho mas corto que su original huele a resumen o a corte. */
    private static final int SUMMARY_MIN_SOURCE = 200;
    private static final double SUMMARY_MIN_RATIO = 0.3;

    private final JsonMapper json = JsonMapper.builder().build();

    // -----------------------------------------------------------------------------------------------------------
    // Segmentar
    // -----------------------------------------------------------------------------------------------------------

    @Override
    public SegmentedDocument segment(String documentJson) {
        Walker walker = new Walker(null);
        walker.walk(parse(documentJson), "");
        return new SegmentedDocument(walker.units, String.join(",", walker.kinds));
    }

    @Override
    public RebuiltDocument rebuild(String documentJson, Map<String, String> adaptedMarkup) {
        JsonNode root = parse(documentJson).deepCopy();
        Walker walker = new Walker(adaptedMarkup);
        walker.walk(root, "");
        if (walker.missing != null) {
            throw new InvalidMarkupException("missing unit " + walker.missing);
        }
        return new RebuiltDocument(json.writeValueAsString(root), countWords(root));
    }

    /** Recorre el documento en el orden de los fragmentos; con {@code replacements}, ademas los sustituye. */
    private final class Walker {

        private final Map<String, String> replacements;
        private final List<AdaptationUnit> units = new ArrayList<>();
        private final List<String> kinds = new ArrayList<>();
        private boolean sceneStart = true;
        private String missing;

        Walker(Map<String, String> replacements) {
            this.replacements = replacements;
        }

        void walk(JsonNode node, String container) {
            if (node == null || !node.isObject()) {
                return;
            }
            String type = node.path("type").asString("");
            switch (type) {
                case "paragraph", "heading" -> textBlock((ObjectNode) node, type, container);
                case "image" -> image((ObjectNode) node);
                case "horizontalRule" -> sceneStart = true;
                default -> {
                    String inner = switch (type) {
                        case "listItem" -> "list";
                        case "blockquote" -> "quote";
                        default -> container;
                    };
                    for (JsonNode child : node.path(CONTENT)) {
                        walk(child, inner.isEmpty() ? container : inner);
                    }
                }
            }
        }

        private void textBlock(ObjectNode node, String type, String container) {
            String markup = inlineMarkup(node.path(CONTENT));
            if (plainText(markup).isBlank()) {
                return; // parrafo vacio: se conserva tal cual
            }
            AdaptationUnit.Kind kind = kindOf(type, container);
            boolean scene = sceneStart || kind == AdaptationUnit.Kind.HEADING;
            sceneStart = false;
            String id = add(kind, markup, scene);
            if (replacements != null) {
                String adapted = replacements.get(id);
                if (adapted == null) {
                    missing = missing == null ? id : missing;
                    return;
                }
                node.set(CONTENT, inlineNodes(adapted));
            }
        }

        private static AdaptationUnit.Kind kindOf(String type, String container) {
            if ("heading".equals(type)) {
                return AdaptationUnit.Kind.HEADING;
            }
            return switch (container) {
                case "list" -> AdaptationUnit.Kind.LIST_ITEM;
                case "quote" -> AdaptationUnit.Kind.QUOTE;
                default -> AdaptationUnit.Kind.PARAGRAPH;
            };
        }

        private void image(ObjectNode node) {
            String alt = node.path("attrs").path("alt").asString("");
            if (alt.isBlank()) {
                return;
            }
            String id = add(AdaptationUnit.Kind.IMAGE_ALT, escape(alt), false);
            if (replacements != null) {
                String adapted = replacements.get(id);
                if (adapted == null) {
                    missing = missing == null ? id : missing;
                    return;
                }
                ((ObjectNode) node.path("attrs")).put("alt", truncate(plainText(adapted).replace('\n', ' '), 300));
            }
        }

        private String add(AdaptationUnit.Kind kind, String markup, boolean scene) {
            String id = "u" + (units.size() + 1);
            units.add(new AdaptationUnit(id, kind, markup, scene));
            kinds.add(kind.name());
            return id;
        }
    }

    /** Contenido en linea -> marcado ({@code <b>..</b>}, {@code <br/>}). Une textos contiguos con las mismas marcas. */
    static String inlineMarkup(JsonNode content) {
        StringBuilder out = new StringBuilder();
        for (JsonNode child : content) {
            String type = child.path("type").asString("");
            if ("hardBreak".equals(type)) {
                out.append("<br/>");
            } else if ("text".equals(type)) {
                Set<String> marks = new HashSet<>();
                child.path("marks").forEach(m -> marks.add(m.path("type").asString("")));
                List<String> tags = TAG_BY_MARK.entrySet().stream().filter(e -> marks.contains(e.getKey()))
                        .map(Map.Entry::getValue).toList();
                tags.forEach(t -> out.append('<').append(t).append('>'));
                out.append(escape(child.path("text").asString("")));
                for (int i = tags.size() - 1; i >= 0; i--) {
                    out.append("</").append(tags.get(i)).append('>');
                }
            }
        }
        return out.toString().replaceAll("</([bius])><\\1>", "");
    }

    // -----------------------------------------------------------------------------------------------------------
    // Marcado
    // -----------------------------------------------------------------------------------------------------------

    /** Un trozo de texto con sus marcas, o un salto de linea ({@code text == null}). */
    private record Piece(String text, List<String> marks) {
    }

    /** Lee el marcado; lanza {@link InvalidMarkupException} si una etiqueta es desconocida o no cierra bien. */
    private static List<Piece> parseMarkup(String markup) {
        List<Piece> pieces = new ArrayList<>();
        List<String> open = new ArrayList<>();
        Matcher m = TAG.matcher(markup);
        int at = 0;
        while (m.find()) {
            addText(pieces, markup.substring(at, m.start()), open);
            at = m.end();
            String tag = m.group(2);
            boolean closing = !m.group(1).isEmpty();
            if ("br".equals(tag) && !closing) {
                pieces.add(new Piece(null, List.of()));
                continue;
            }
            String mark = MARK_BY_TAG.get(tag);
            if (mark == null || !m.group(3).isEmpty()) {
                throw new InvalidMarkupException("unknown tag <" + m.group(1) + tag + ">");
            }
            applyTag(open, tag, mark, closing);
        }
        addText(pieces, markup.substring(at), open);
        if (!open.isEmpty()) {
            throw new InvalidMarkupException("unclosed tag for " + open.getLast());
        }
        return pieces;
    }

    /** Abre o cierra una marca: los cierres deben ir en orden y una marca no se anida en si misma. */
    private static void applyTag(List<String> open, String tag, String mark, boolean closing) {
        if (!closing) {
            if (open.contains(mark)) {
                throw new InvalidMarkupException("nested <" + tag + ">");
            }
            open.add(mark);
            return;
        }
        if (open.isEmpty() || !open.getLast().equals(mark)) {
            throw new InvalidMarkupException("unbalanced </" + tag + ">");
        }
        open.removeLast();
    }

    private static void addText(List<Piece> pieces, String raw, List<String> open) {
        if (raw.isEmpty()) {
            return;
        }
        if (raw.indexOf('<') >= 0) {
            throw new InvalidMarkupException("stray '<'");
        }
        pieces.add(new Piece(unescape(raw), List.copyOf(open)));
    }

    private ArrayNode inlineNodes(String markup) {
        ArrayNode nodes = json.createArrayNode();
        for (Piece piece : parseMarkup(markup)) {
            if (piece.text() == null) {
                nodes.addObject().put("type", "hardBreak");
                continue;
            }
            ObjectNode text = nodes.addObject().put("type", "text").put("text", piece.text());
            if (!piece.marks().isEmpty()) {
                ArrayNode marks = text.putArray("marks");
                TAG_BY_MARK.keySet().stream().filter(piece.marks()::contains)
                        .forEach(mark -> marks.addObject().put("type", mark));
            }
        }
        return nodes;
    }

    @Override
    public void validateMarkup(String markup) {
        if (markup == null) {
            throw new InvalidMarkupException("empty unit");
        }
        parseMarkup(markup);
    }

    @Override
    public String plainText(String markup) {
        StringBuilder out = new StringBuilder();
        for (Piece piece : parseMarkup(markup)) {
            out.append(piece.text() == null ? "\n" : piece.text());
        }
        return out.toString();
    }

    static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    static String unescape(String text) {
        return text.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
                .replace("&amp;", "&");
    }

    // -----------------------------------------------------------------------------------------------------------
    // Peticion y respuesta de la IA
    // -----------------------------------------------------------------------------------------------------------

    @Override
    public String encodeBatch(AdaptationBatch batch) {
        ObjectNode root = json.createObjectNode();
        root.put("story", batch.storyTitle());
        root.put("book", batch.bookTitle());
        if (batch.chapterTitle() != null) {
            root.put("chapterTitle", batch.chapterTitle());
        }
        strings(root.putArray("previousChapterEnding"), batch.previousChapterEnding());
        strings(root.putArray("precedingOriginal"), batch.precedingOriginal());
        strings(root.putArray("precedingAdapted"), batch.precedingAdapted());
        ArrayNode units = root.putArray(UNITS);
        for (AdaptationUnit unit : batch.units()) {
            units.addObject().put("id", unit.id()).put("kind", unit.kind().name()).put("text", unit.markup());
        }
        return json.writeValueAsString(root);
    }

    private static void strings(ArrayNode array, List<String> values) {
        values.forEach(array::add);
    }

    @Override
    public AdaptationReply decodeReply(String text, AdaptationBatch batch) {
        JsonNode root = readReply(text);
        Map<String, AdaptationUnit> expected = new LinkedHashMap<>();
        batch.units().forEach(u -> expected.put(u.id(), u));
        Map<String, String> adapted = new LinkedHashMap<>();
        Map<String, String> problems = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        for (JsonNode item : root.path(UNITS)) {
            String id = item.path("id").asString("");
            AdaptationUnit source = expected.get(id);
            if (source == null || !seen.add(id)) {
                throw new InvalidMarkupException("unexpected or repeated unit " + truncate(id, 20));
            }
            try {
                adapted.put(id, adaptedUnit(source, item.path("text").asString(null)));
            } catch (InvalidMarkupException e) {
                String message = e.getMessage();
                problems.put(id, message.contains(id) ? message : "unit " + id + ": " + message);
            }
        }
        // Los fragmentos que la IA omitio: se piden otra vez, solos.
        expected.keySet().stream().filter(id -> !seen.contains(id))
                .forEach(id -> problems.put(id, "missing unit " + id));
        return new AdaptationReply(batch.chapterTitle() == null ? null : readTitle(root), adapted, problems);
    }

    @Override
    public String encodeFields(Map<String, String> fields) {
        ObjectNode root = json.createObjectNode();
        fields.forEach(root::put);
        return json.writeValueAsString(root);
    }

    @Override
    public Map<String, String> decodeFields(String text) {
        JsonNode root;
        try {
            root = json.readTree(unfence(text == null ? "" : text.strip()));
        } catch (JacksonException e) {
            throw new InvalidMarkupException("the answer is not JSON");
        }
        if (root == null || !root.isObject()) {
            throw new InvalidMarkupException("the answer is not a JSON object");
        }
        Map<String, String> fields = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> field : root.properties()) {
            if (field.getValue().isString()) {
                fields.put(field.getKey(), field.getValue().asString());
            }
        }
        return fields;
    }

    /** El JSON de la respuesta, quitando si viene un bloque {@code ```json ... ```}. */
    private JsonNode readReply(String text) {
        JsonNode root;
        try {
            root = json.readTree(unfence(text == null ? "" : text.strip()));
        } catch (JacksonException e) {
            throw new InvalidMarkupException("the answer is not JSON");
        }
        if (root == null || !root.isObject() || !root.path(UNITS).isArray()) {
            throw new InvalidMarkupException("the answer has no units");
        }
        return root;
    }

    /** Sin expresiones regulares (evita el retroceso en respuestas grandes). */
    static String unfence(String body) {
        if (!body.startsWith(FENCE) || !body.endsWith(FENCE) || body.length() < 2 * FENCE.length()) {
            return body;
        }
        String inner = body.substring(FENCE.length(), body.length() - FENCE.length());
        if (inner.startsWith("json")) {
            inner = inner.substring(4);
        }
        return inner.strip();
    }

    /** Valida un fragmento adaptado: marcado correcto, no vacio y no resumido. */
    private String adaptedUnit(AdaptationUnit source, String markup) {
        validateMarkup(markup);
        String plain = plainText(markup).strip();
        String sourcePlain = plainText(source.markup()).strip();
        if (plain.isEmpty()) {
            throw new InvalidMarkupException("unit " + source.id() + " is empty");
        }
        if (sourcePlain.length() >= SUMMARY_MIN_SOURCE && plain.length() < sourcePlain.length() * SUMMARY_MIN_RATIO) {
            throw new InvalidMarkupException("unit " + source.id() + " looks summarized or cut");
        }
        return source.kind() == AdaptationUnit.Kind.IMAGE_ALT ? escape(plain) : markup;
    }

    private static String readTitle(JsonNode root) {
        String title = root.path("title").asString("").strip();
        if (title.isEmpty() || title.indexOf('<') >= 0) {
            throw new InvalidMarkupException("missing or invalid title");
        }
        return title;
    }

    // -----------------------------------------------------------------------------------------------------------

    private JsonNode parse(String documentJson) {
        try {
            JsonNode root = json.readTree(documentJson);
            if (root == null || !root.isObject() || !"doc".equals(root.path("type").asString(""))) {
                throw new IllegalArgumentException("not an editor document");
            }
            return root;
        } catch (JacksonException e) {
            throw new IllegalArgumentException("not an editor document");
        }
    }

    /** Mismo criterio que TiptapDocument (api-rest): letras y numeros, con apostrofos y guiones internos. */
    private static int countWords(JsonNode node) {
        if ("text".equals(node.path("type").asString(""))) {
            Matcher m = WORD.matcher(node.path("text").asString(""));
            int words = 0;
            while (m.find()) {
                words++;
            }
            return words;
        }
        int words = 0;
        for (JsonNode child : node.path(CONTENT)) {
            words += countWords(child);
        }
        return words;
    }

    private static String truncate(String text, int max) {
        return text.length() > max ? text.substring(0, max) : text;
    }
}
