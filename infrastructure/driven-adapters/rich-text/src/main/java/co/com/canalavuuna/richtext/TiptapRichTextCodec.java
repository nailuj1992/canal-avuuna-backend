package co.com.canalavuuna.richtext;

import co.com.canalavuuna.model.sync.BlockType;
import co.com.canalavuuna.model.sync.ContentFacts;
import co.com.canalavuuna.model.sync.ManuscriptBlock;
import co.com.canalavuuna.model.sync.ManuscriptRun;
import co.com.canalavuuna.model.sync.RenderedContent;
import co.com.canalavuuna.model.sync.SyncNotice;
import co.com.canalavuuna.model.sync.gateways.RichTextCodec;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Convierte el manuscrito intermedio al documento del editor (JSON de Tiptap), usando solo los nodos, marcas y
 * atributos que el editor admite (los mismos que valida el API al guardar un capitulo), y obtiene la forma normalizada
 * de un documento para comparar textos sin falsos cambios (atributos vacios, espacios, parrafos en blanco...).
 */
@Component
public class TiptapRichTextCodec implements RichTextCodec {

    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    /** El mismo criterio de palabra que el editor y el API (cuantificadores posesivos: sin retroceso). */
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]++(?:['’\\-][\\p{L}\\p{N}]++)*+");
    private static final Pattern SCENE_BREAK = Pattern.compile("^\\s*+([*#~·•—–\\-_=+]\\s*+){1,7}$");
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cc}\\uFFFE\\uFFFF&&[^\\n\\t]]");
    private static final Pattern WARNING_CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,39}");
    private static final Pattern SPACES = Pattern.compile("[\\s\\u00A0\\u2007\\u202F]+");
    private static final Pattern IMAGE_PATH = Pattern.compile("[a-z0-9][a-z0-9/._-]{0,200}");
    private static final String TYPE = "type";
    private static final String TEXT = "text";
    private static final String CONTENT = "content";
    private static final String ATTRS = "attrs";
    private static final String MARKS = "marks";
    private static final String PARAGRAPH = "paragraph";
    private static final String HEADING = "heading";
    private static final String IMAGE = "image";
    private static final String HARD_BREAK = "hardBreak";
    private static final String HORIZONTAL_RULE = "horizontalRule";
    private static final String ORDERED_LIST = "orderedList";
    private static final String BULLET_LIST = "bulletList";
    private static final String CENTER = "center";
    private static final Set<String> ALIGNMENTS = Set.of(CENTER, "right", "justify");
    private static final Set<String> CONTAINERS = Set.of("blockquote", BULLET_LIST, ORDERED_LIST);
    private static final int MAX_ALT = 300;
    private static final int MAX_LIST_DEPTH = 6;

    // ------------------------------------------------------------------------------------------------ conversion

    @Override
    public RenderedContent render(List<ManuscriptBlock> blocks, UnaryOperator<String> imageUrl,
                                  String imageUrlPrefix) {
        Render render = new Render(imageUrl, imageUrlPrefix);
        int i = 0;
        while (i < blocks.size()) {
            i = render.block(blocks, i);
        }
        return render.finish();
    }

    private static String typeOf(JsonNode node) {
        return node.path(TYPE).asString("");
    }

    private static boolean isType(JsonNode node, String type) {
        return type.equals(typeOf(node));
    }

    private static ObjectNode node(String type) {
        return NODES.objectNode().put(TYPE, type);
    }

    private static final class Render {
        final UnaryOperator<String> imageUrl;
        final String prefix;
        final ArrayNode content = NODES.arrayNode();
        final List<SyncNotice> notices = new ArrayList<>();
        final Set<String> images = new LinkedHashSet<>();
        final StringBuilder plain = new StringBuilder();
        int words;

        Render(UnaryOperator<String> imageUrl, String prefix) {
            this.imageUrl = imageUrl;
            this.prefix = prefix;
        }

        /** Convierte el bloque {@code i} (y los que van con el) y devuelve donde sigue. */
        int block(List<ManuscriptBlock> blocks, int i) {
            ManuscriptBlock block = blocks.get(i);
            warnings(block);
            switch (block.type()) {
                case LIST_ITEM -> {
                    int end = runEnd(blocks, i, b -> b.type() == BlockType.LIST_ITEM);
                    lists(blocks.subList(i, end));
                    return end;
                }
                case PARAGRAPH -> {
                    if (block.quote()) {
                        int end = runEnd(blocks, i, b -> b.type() == BlockType.PARAGRAPH && b.quote());
                        quote(blocks.subList(i, end));
                        return end;
                    }
                    paragraph(block, content);
                }
                case IMAGE -> image(block);
                case SCENE_BREAK -> rule();
                case UNSUPPORTED -> notices.add(SyncNotice.warning("UNSUPPORTED_ELEMENT", null, block.seq()));
                case PAGE_BREAK -> {
                    // Un capitulo es una pagina: los saltos no se conservan.
                }
            }
            return i + 1;
        }

        private static int runEnd(List<ManuscriptBlock> blocks, int start, Predicate<ManuscriptBlock> same) {
            int end = start;
            while (end < blocks.size() && same.test(blocks.get(end))) {
                end++;
            }
            return end;
        }

        private void warnings(ManuscriptBlock block) {
            block.warnings().stream().filter(w -> WARNING_CODE.matcher(w).matches())
                    .forEach(w -> notices.add(SyncNotice.warning(w, null, block.seq())));
        }

        void paragraph(ManuscriptBlock block, ArrayNode target) {
            String text = block.text();
            if (text.isBlank()) {
                return;
            }
            if (SCENE_BREAK.matcher(text).matches() && target == content) {
                rule();
                return;
            }
            ObjectNode node;
            if (block.outlineLevel() != null && target == content) {
                node = node(HEADING);
                ObjectNode attrs = node.putObject(ATTRS);
                attrs.put("level", block.outlineLevel() <= 1 ? 2 : 3);
                align(block, attrs);
            } else {
                node = node(PARAGRAPH);
                ObjectNode attrs = NODES.objectNode();
                align(block, attrs);
                if (!attrs.isEmpty()) {
                    node.set(ATTRS, attrs);
                }
            }
            ArrayNode inline = inline(block.runs());
            if (!inline.isEmpty()) {
                node.set(CONTENT, inline);
            }
            target.add(node);
            line(text);
        }

        void quote(List<ManuscriptBlock> paragraphs) {
            ObjectNode quote = node("blockquote");
            ArrayNode inner = quote.putArray(CONTENT);
            for (ManuscriptBlock block : paragraphs) {
                paragraph(block, inner);
            }
            if (!inner.isEmpty()) {
                content.add(quote);
            }
        }

        /** Listas seguidas, con sus niveles anidados. */
        void lists(List<ManuscriptBlock> items) {
            int[] index = {0};
            while (index[0] < items.size()) {
                ObjectNode list = list(items, index, level(items.get(index[0])));
                if (list != null) {
                    content.add(list);
                }
            }
        }

        private ObjectNode list(List<ManuscriptBlock> items, int[] index, int level) {
            ManuscriptBlock first = items.get(index[0]);
            boolean ordered = ordered(first);
            ObjectNode list = node(ordered ? ORDERED_LIST : BULLET_LIST);
            if (ordered && first.list().start() != null && first.list().start() > 1) {
                list.putObject(ATTRS).put("start", first.list().start());
            }
            ArrayNode entries = list.putArray(CONTENT);
            ObjectNode lastItem = null;
            while (index[0] < items.size() && belongs(items.get(index[0]), level, ordered, lastItem)) {
                ManuscriptBlock item = items.get(index[0]);
                int itemLevel = level(item);
                if (itemLevel > level && lastItem != null) {
                    ObjectNode nested = list(items, index, itemLevel);
                    if (nested != null) {
                        ((ArrayNode) lastItem.get(CONTENT)).add(nested);
                    }
                } else {
                    lastItem = entry(item);
                    entries.add(lastItem);
                    index[0]++;
                }
            }
            return entries.isEmpty() ? null : list;
        }

        /** Si el elemento sigue en esta lista (o en una anidada dentro de ella). */
        private static boolean belongs(ManuscriptBlock item, int level, boolean ordered, ObjectNode lastItem) {
            int itemLevel = level(item);
            if (itemLevel < level) {
                return false;
            }
            return itemLevel != level || ordered(item) == ordered || lastItem == null;
        }

        private ObjectNode entry(ManuscriptBlock item) {
            ObjectNode entry = node("listItem");
            ArrayNode inner = entry.putArray(CONTENT);
            paragraph(item, inner);
            if (inner.isEmpty()) {
                inner.add(node(PARAGRAPH));
            }
            return entry;
        }

        private static boolean ordered(ManuscriptBlock item) {
            return item.list() != null && item.list().ordered();
        }

        private static int level(ManuscriptBlock item) {
            return item.list() == null ? 0 : Math.max(0, Math.min(MAX_LIST_DEPTH, item.list().level()));
        }

        void image(ManuscriptBlock block) {
            String url = block.imageSha256() == null ? null : imageUrl.apply(block.imageSha256());
            if (url == null || prefix == null || !url.startsWith(prefix)
                    || !IMAGE_PATH.matcher(url.substring(prefix.length())).matches() || url.contains("..")) {
                notices.add(SyncNotice.warning("IMAGE_SKIPPED", null, block.seq()));
                return;
            }
            ObjectNode node = node(IMAGE);
            ObjectNode attrs = node.putObject(ATTRS);
            attrs.put("src", url);
            String alt = block.imageAlt() == null ? null : clean(block.imageAlt()).strip();
            if (alt != null && !alt.isEmpty()) {
                attrs.put("alt", alt.length() > MAX_ALT ? alt.substring(0, MAX_ALT) : alt);
            }
            attrs.put("align", CENTER);
            content.add(node);
            images.add(url);
        }

        void rule() {
            if (!content.isEmpty() && !isType(content.get(content.size() - 1), HORIZONTAL_RULE)) {
                content.add(node(HORIZONTAL_RULE));
            }
        }

        private static void align(ManuscriptBlock block, ObjectNode attrs) {
            if (block.align() != null && ALIGNMENTS.contains(block.align())) {
                attrs.put("textAlign", block.align());
            }
        }

        /** Texto con formato; los saltos de linea son {@code hardBreak}. */
        private ArrayNode inline(List<ManuscriptRun> runs) {
            ArrayNode result = NODES.arrayNode();
            ObjectNode previous = null;
            String previousMarks = null;
            for (ManuscriptRun run : runs) {
                String marks = marks(run);
                String[] lines = clean(run.text()).replace('\t', ' ').split("\n", -1);
                for (int l = 0; l < lines.length; l++) {
                    if (l > 0) {
                        result.add(node(HARD_BREAK));
                        previous = null;
                    }
                    if (!lines[l].isEmpty()) {
                        previous = appendText(result, previous, previous != null && marks.equals(previousMarks),
                                lines[l], marks);
                        previousMarks = marks;
                    }
                }
            }
            trimBreaks(result);
            for (JsonNode node : result) {
                if (isType(node, TEXT)) {
                    words += count(node.path(TEXT).asString(""));
                }
            }
            return result;
        }

        /** Sin saltos al principio ni al final. */
        private static void trimBreaks(ArrayNode result) {
            while (!result.isEmpty() && isType(result.get(0), HARD_BREAK)) {
                result.remove(0);
            }
            while (!result.isEmpty() && isType(result.get(result.size() - 1), HARD_BREAK)) {
                result.remove(result.size() - 1);
            }
        }

        /** Une el texto al anterior si tiene el mismo formato; si no, agrega un nodo nuevo. */
        private static ObjectNode appendText(ArrayNode result, ObjectNode previous, boolean samePrevious,
                                             String text, String marks) {
            if (samePrevious) {
                previous.put(TEXT, previous.path(TEXT).asString() + text);
                return previous;
            }
            ObjectNode node = node(TEXT);
            node.put(TEXT, text);
            if (!marks.isEmpty()) {
                ArrayNode list = node.putArray(MARKS);
                for (String mark : marks.split(",")) {
                    list.add(node(mark));
                }
            }
            result.add(node);
            return node;
        }

        private static String marks(ManuscriptRun run) {
            List<String> marks = new ArrayList<>();
            if (run.bold()) {
                marks.add("bold");
            }
            if (run.italic()) {
                marks.add("italic");
            }
            if (run.underline()) {
                marks.add("underline");
            }
            if (run.strike()) {
                marks.add("strike");
            }
            return String.join(",", marks);
        }

        private void line(String text) {
            if (!plain.isEmpty()) {
                plain.append('\n');
            }
            plain.append(clean(text));
        }

        private static String clean(String text) {
            return CONTROL.matcher(text).replaceAll("");
        }

        RenderedContent finish() {
            while (!content.isEmpty() && isType(content.get(content.size() - 1), HORIZONTAL_RULE)) {
                content.remove(content.size() - 1);
            }
            ObjectNode doc = node("doc");
            ArrayNode body = doc.putArray(CONTENT);
            if (content.isEmpty()) {
                body.add(node(PARAGRAPH));
            } else {
                body.addAll(content);
            }
            return new RenderedContent(JSON.writeValueAsString(doc), words, plain.toString(), images, notices);
        }
    }

    private static int count(String text) {
        Matcher matcher = WORD.matcher(text);
        int n = 0;
        while (matcher.find()) {
            n++;
        }
        return n;
    }

    // ---------------------------------------------------------------------------------------------- normalizacion

    @Override
    public ContentFacts inspect(String documentJson) {
        JsonNode doc;
        try {
            doc = JSON.readTree(documentJson == null ? "{}" : documentJson);
        } catch (RuntimeException e) {
            doc = NODES.objectNode();
        }
        Inspect inspect = new Inspect();
        JsonNode canonical = inspect.canonical(doc);
        return new ContentFacts(canonical == null ? "{}" : JSON.writeValueAsString(canonical),
                inspect.plain.toString().strip(), inspect.words, inspect.images);
    }

    private static final class Inspect {
        final StringBuilder plain = new StringBuilder();
        final Set<String> images = new LinkedHashSet<>();
        int words;

        /** Claves ordenadas, sin atributos vacios o por defecto, sin parrafos vacios y con el texto unido. */
        JsonNode canonical(JsonNode node) {
            if (!node.isObject()) {
                return null;
            }
            String type = typeOf(node);
            if (TEXT.equals(type)) {
                return canonicalText(node);
            }
            if (IMAGE.equals(type)) {
                collectImage(node);
            }
            ArrayNode children = children(node);
            if ((PARAGRAPH.equals(type) || HEADING.equals(type)) && !textBlock(children)) {
                return null;
            }
            if (children.isEmpty() && CONTAINERS.contains(type)) {
                return null;
            }
            ObjectNode result = NODES.objectNode();
            ObjectNode attrs = attrs(type, node.path(ATTRS));
            if (attrs != null && !attrs.isEmpty()) {
                result.set(ATTRS, attrs);
            }
            if (!children.isEmpty()) {
                result.set(CONTENT, children);
            }
            result.put(TYPE, type);
            return result;
        }

        private void collectImage(JsonNode node) {
            String src = node.path(ATTRS).path("src").asString("");
            if (!src.isEmpty()) {
                images.add(src);
            }
        }

        /** Hijos ya normalizados, con el texto contiguo unido y sin espacios en los extremos. */
        private ArrayNode children(JsonNode node) {
            ArrayNode children = NODES.arrayNode();
            for (JsonNode child : node.path(CONTENT)) {
                JsonNode c = canonical(child);
                if (c != null) {
                    children.add(c);
                }
            }
            mergeTexts(children);
            trimSpaces(children);
            return children;
        }

        private static JsonNode canonicalText(JsonNode node) {
            String text = SPACES.matcher(node.path(TEXT).asString("")).replaceAll(" ");
            if (text.isEmpty()) {
                return null;
            }
            ObjectNode result = NODES.objectNode();
            result.put(TEXT, text);
            TreeSet<String> marks = new TreeSet<>();
            for (JsonNode mark : node.path(MARKS)) {
                marks.add(typeOf(mark));
            }
            if (!marks.isEmpty()) {
                ArrayNode list = result.putArray(MARKS);
                marks.forEach(m -> list.add(node(m)));
            }
            result.put(TYPE, TEXT);
            return result;
        }

        /** Cuenta el texto de un parrafo o titulo; devuelve si se conserva (no esta vacio). */
        private boolean textBlock(ArrayNode children) {
            StringBuilder line = new StringBuilder();
            for (JsonNode child : children) {
                line.append(isType(child, HARD_BREAK) ? "\n" : child.path(TEXT).asString(""));
            }
            if (!line.toString().isBlank()) {
                words += count(line.toString());
                if (!plain.isEmpty()) {
                    plain.append('\n');
                }
                plain.append(line);
            }
            return !children.valueStream().allMatch(c -> isType(c, HARD_BREAK));
        }

        /** Atributos en orden, sin nulos ni valores por defecto. */
        private static ObjectNode attrs(String type, JsonNode attrs) {
            if (!attrs.isObject()) {
                return null;
            }
            ObjectNode result = NODES.objectNode();
            new TreeSet<>(attrs.propertyNames()).forEach(name -> {
                JsonNode value = attrs.get(name);
                if (value != null && !value.isNull() && !isDefault(type, name, value)) {
                    result.set(name, value);
                }
            });
            return result;
        }

        private static boolean isDefault(String type, String name, JsonNode value) {
            return ("textAlign".equals(name) && "left".equals(value.asString("")))
                    || (IMAGE.equals(type) && "align".equals(name) && CENTER.equals(value.asString("")))
                    || (ORDERED_LIST.equals(type) && "start".equals(name) && value.asInt(1) == 1);
        }

        private static void mergeTexts(ArrayNode children) {
            for (int i = children.size() - 1; i > 0; i--) {
                JsonNode a = children.get(i - 1);
                JsonNode b = children.get(i);
                if (isType(a, TEXT) && isType(b, TEXT) && a.path(MARKS).equals(b.path(MARKS))) {
                    ((ObjectNode) a).put(TEXT, a.path(TEXT).asString() + b.path(TEXT).asString());
                    children.remove(i);
                }
            }
            for (JsonNode child : children) {
                if (isType(child, TEXT)) {
                    ((ObjectNode) child).put(TEXT, SPACES.matcher(child.path(TEXT).asString()).replaceAll(" "));
                }
            }
        }

        /** Los espacios al principio y al final de un parrafo no se ven. */
        private static void trimSpaces(ArrayNode children) {
            if (!children.isEmpty() && isType(children.get(0), TEXT)) {
                trimEdge(children, 0, children.get(0).path(TEXT).asString().stripLeading());
            }
            int last = children.size() - 1;
            if (last >= 0 && isType(children.get(last), TEXT)) {
                trimEdge(children, last, children.get(last).path(TEXT).asString().stripTrailing());
            }
        }

        private static void trimEdge(ArrayNode children, int index, String text) {
            if (text.isEmpty()) {
                children.remove(index);
            } else {
                ((ObjectNode) children.get(index)).put(TEXT, text);
            }
        }
    }
}
