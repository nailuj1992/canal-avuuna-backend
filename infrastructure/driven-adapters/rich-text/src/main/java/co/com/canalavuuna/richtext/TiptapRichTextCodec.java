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
import java.util.function.Function;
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
    /** El mismo criterio de palabra que el editor y el API. */
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+(?:['’\\-][\\p{L}\\p{N}]+)*");
    private static final Pattern SCENE_BREAK = Pattern.compile("^\\s*([*#~·•—–\\-_=+]\\s*){1,7}$");
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cc}&&[^\\n\\t]]|[\\uFFFE\\uFFFF]");
    private static final Pattern WARNING_CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,39}");
    private static final Pattern SPACES = Pattern.compile("[\\s\\u00A0\\u2007\\u202F]+");
    private static final Pattern IMAGE_PATH = Pattern.compile("[a-z0-9][a-z0-9/._-]{0,200}");
    private static final Set<String> ALIGNMENTS = Set.of("center", "right", "justify");
    private static final int MAX_ALT = 300;
    private static final int MAX_LIST_DEPTH = 6;

    // ------------------------------------------------------------------------------------------------ conversion

    @Override
    public RenderedContent render(List<ManuscriptBlock> blocks, Function<String, String> imageUrl,
                                  String imageUrlPrefix) {
        Render render = new Render(imageUrl, imageUrlPrefix);
        int i = 0;
        while (i < blocks.size()) {
            ManuscriptBlock block = blocks.get(i);
            for (String warning : block.warnings()) {
                if (WARNING_CODE.matcher(warning).matches()) {
                    render.notices.add(SyncNotice.warning(warning, null, block.seq()));
                }
            }
            switch (block.type()) {
                case LIST_ITEM -> {
                    int end = i;
                    while (end < blocks.size() && blocks.get(end).type() == BlockType.LIST_ITEM) {
                        end++;
                    }
                    render.lists(blocks.subList(i, end));
                    i = end;
                    continue;
                }
                case PARAGRAPH -> {
                    if (block.quote()) {
                        int end = i;
                        while (end < blocks.size() && blocks.get(end).type() == BlockType.PARAGRAPH
                                && blocks.get(end).quote()) {
                            end++;
                        }
                        render.quote(blocks.subList(i, end));
                        i = end;
                        continue;
                    }
                    render.paragraph(block, render.content);
                }
                case IMAGE -> render.image(block);
                case SCENE_BREAK -> render.rule();
                case UNSUPPORTED -> render.notices.add(SyncNotice.warning("UNSUPPORTED_ELEMENT", null, block.seq()));
                case PAGE_BREAK -> {
                    // Un capitulo es una pagina: los saltos no se conservan.
                }
            }
            i++;
        }
        return render.finish();
    }

    private static final class Render {
        final Function<String, String> imageUrl;
        final String prefix;
        final ArrayNode content = NODES.arrayNode();
        final List<SyncNotice> notices = new ArrayList<>();
        final Set<String> images = new LinkedHashSet<>();
        final StringBuilder plain = new StringBuilder();
        int words;

        Render(Function<String, String> imageUrl, String prefix) {
            this.imageUrl = imageUrl;
            this.prefix = prefix;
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
            ObjectNode node = NODES.objectNode();
            if (block.outlineLevel() != null && target == content) {
                node.put("type", "heading");
                ObjectNode attrs = node.putObject("attrs");
                attrs.put("level", block.outlineLevel() <= 1 ? 2 : 3);
                align(block, attrs);
            } else {
                node.put("type", "paragraph");
                ObjectNode attrs = NODES.objectNode();
                align(block, attrs);
                if (!attrs.isEmpty()) {
                    node.set("attrs", attrs);
                }
            }
            ArrayNode inline = inline(block.runs());
            if (!inline.isEmpty()) {
                node.set("content", inline);
            }
            target.add(node);
            line(text);
        }

        void quote(List<ManuscriptBlock> paragraphs) {
            ObjectNode quote = NODES.objectNode();
            quote.put("type", "blockquote");
            ArrayNode inner = quote.putArray("content");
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
            boolean ordered = first.list() != null && first.list().ordered();
            ObjectNode list = NODES.objectNode();
            list.put("type", ordered ? "orderedList" : "bulletList");
            if (ordered && first.list().start() != null && first.list().start() > 1) {
                list.putObject("attrs").put("start", first.list().start());
            }
            ArrayNode entries = list.putArray("content");
            ObjectNode lastItem = null;
            while (index[0] < items.size()) {
                ManuscriptBlock item = items.get(index[0]);
                int itemLevel = level(item);
                boolean itemOrdered = item.list() != null && item.list().ordered();
                if (itemLevel < level || (itemLevel == level && itemOrdered != ordered && lastItem != null)) {
                    break;
                }
                if (itemLevel > level && lastItem != null) {
                    ObjectNode nested = list(items, index, itemLevel);
                    if (nested != null) {
                        ((ArrayNode) lastItem.get("content")).add(nested);
                    }
                    continue;
                }
                ObjectNode entry = NODES.objectNode();
                entry.put("type", "listItem");
                ArrayNode inner = entry.putArray("content");
                paragraph(item, inner);
                if (inner.isEmpty()) {
                    inner.add(NODES.objectNode().put("type", "paragraph"));
                }
                entries.add(entry);
                lastItem = entry;
                index[0]++;
            }
            return entries.isEmpty() ? null : list;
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
            ObjectNode node = NODES.objectNode();
            node.put("type", "image");
            ObjectNode attrs = node.putObject("attrs");
            attrs.put("src", url);
            String alt = block.imageAlt() == null ? null : clean(block.imageAlt()).strip();
            if (alt != null && !alt.isEmpty()) {
                attrs.put("alt", alt.length() > MAX_ALT ? alt.substring(0, MAX_ALT) : alt);
            }
            attrs.put("align", "center");
            content.add(node);
            images.add(url);
        }

        void rule() {
            if (!content.isEmpty() && !"horizontalRule".equals(content.get(content.size() - 1).path("type")
                    .asString(""))) {
                content.add(NODES.objectNode().put("type", "horizontalRule"));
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
                String text = clean(run.text()).replace('\t', ' ');
                String[] lines = text.split("\n", -1);
                for (int l = 0; l < lines.length; l++) {
                    if (l > 0) {
                        result.add(NODES.objectNode().put("type", "hardBreak"));
                        previous = null;
                    }
                    if (lines[l].isEmpty()) {
                        continue;
                    }
                    String marks = marks(run);
                    if (previous != null && marks.equals(previousMarks)) {
                        previous.put("text", previous.path("text").asString() + lines[l]);
                        continue;
                    }
                    ObjectNode node = NODES.objectNode();
                    node.put("type", "text");
                    node.put("text", lines[l]);
                    if (!marks.isEmpty()) {
                        ArrayNode list = node.putArray("marks");
                        for (String mark : marks.split(",")) {
                            list.add(NODES.objectNode().put("type", mark));
                        }
                    }
                    result.add(node);
                    previous = node;
                    previousMarks = marks;
                }
            }
            // Sin saltos al principio ni al final.
            while (!result.isEmpty() && "hardBreak".equals(result.get(0).path("type").asString(""))) {
                result.remove(0);
            }
            while (!result.isEmpty() && "hardBreak".equals(result.get(result.size() - 1).path("type").asString(""))) {
                result.remove(result.size() - 1);
            }
            for (JsonNode node : result) {
                if ("text".equals(node.path("type").asString(""))) {
                    words += count(node.path("text").asString(""));
                }
            }
            return result;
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

        RenderedContent finish() {
            while (!content.isEmpty() && "horizontalRule".equals(content.get(content.size() - 1).path("type")
                    .asString(""))) {
                content.remove(content.size() - 1);
            }
            ObjectNode doc = NODES.objectNode();
            doc.put("type", "doc");
            ArrayNode body = doc.putArray("content");
            if (content.isEmpty()) {
                body.add(NODES.objectNode().put("type", "paragraph"));
            } else {
                body.addAll(content);
            }
            return new RenderedContent(JSON.writeValueAsString(doc), words, plain.toString(), images, notices);
        }
    }

    private static String clean(String text) {
        return CONTROL.matcher(text).replaceAll("");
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
            String type = node.path("type").asString("");
            ObjectNode result = NODES.objectNode();
            ObjectNode attrs = attrs(type, node.path("attrs"));
            if ("text".equals(type)) {
                String text = SPACES.matcher(node.path("text").asString("")).replaceAll(" ");
                if (text.isEmpty()) {
                    return null;
                }
                result.put("text", text);
                TreeSet<String> marks = new TreeSet<>();
                for (JsonNode mark : node.path("marks")) {
                    marks.add(mark.path("type").asString(""));
                }
                if (!marks.isEmpty()) {
                    ArrayNode list = result.putArray("marks");
                    marks.forEach(m -> list.add(NODES.objectNode().put("type", m)));
                }
                result.put("type", type);
                return result;
            }
            if ("image".equals(type)) {
                String src = node.path("attrs").path("src").asString("");
                if (!src.isEmpty()) {
                    images.add(src);
                }
            }
            ArrayNode children = NODES.arrayNode();
            for (JsonNode child : node.path("content")) {
                JsonNode c = canonical(child);
                if (c != null) {
                    children.add(c);
                }
            }
            mergeTexts(children);
            trimSpaces(children);
            boolean textBlock = "paragraph".equals(type) || "heading".equals(type);
            if (textBlock) {
                StringBuilder line = new StringBuilder();
                for (JsonNode child : children) {
                    line.append("hardBreak".equals(child.path("type").asString("")) ? "\n"
                            : child.path("text").asString(""));
                }
                if (!line.toString().isBlank()) {
                    words += count(line.toString());
                    if (!plain.isEmpty()) {
                        plain.append('\n');
                    }
                    plain.append(line);
                }
                if (children.isEmpty() || children.valueStream().allMatch(
                        c -> "hardBreak".equals(c.path("type").asString("")))) {
                    return null;
                }
            }
            if (attrs != null && !attrs.isEmpty()) {
                result.set("attrs", attrs);
            }
            if (!children.isEmpty()) {
                result.set("content", children);
            } else if ("blockquote".equals(type) || "bulletList".equals(type) || "orderedList".equals(type)) {
                return null;
            }
            result.put("type", type);
            return result;
        }

        /** Atributos en orden, sin nulos ni valores por defecto. */
        private static ObjectNode attrs(String type, JsonNode attrs) {
            if (!attrs.isObject()) {
                return null;
            }
            ObjectNode result = NODES.objectNode();
            new TreeSet<>(attrs.propertyNames()).forEach(name -> {
                JsonNode value = attrs.get(name);
                if (value == null || value.isNull()) {
                    return;
                }
                if ("textAlign".equals(name) && "left".equals(value.asString(""))) {
                    return;
                }
                if ("image".equals(type) && "align".equals(name) && "center".equals(value.asString(""))) {
                    return;
                }
                if ("orderedList".equals(type) && "start".equals(name) && value.asInt(1) == 1) {
                    return;
                }
                result.set(name, value);
            });
            return result;
        }

        private static void mergeTexts(ArrayNode children) {
            for (int i = children.size() - 1; i > 0; i--) {
                JsonNode a = children.get(i - 1);
                JsonNode b = children.get(i);
                if ("text".equals(a.path("type").asString("")) && "text".equals(b.path("type").asString(""))
                        && a.path("marks").equals(b.path("marks"))) {
                    ((ObjectNode) a).put("text", a.path("text").asString() + b.path("text").asString());
                    children.remove(i);
                }
            }
            for (JsonNode child : children) {
                if ("text".equals(child.path("type").asString(""))) {
                    ((ObjectNode) child).put("text", SPACES.matcher(child.path("text").asString()).replaceAll(" "));
                }
            }
        }

        /** Los espacios al principio y al final de un parrafo no se ven. */
        private static void trimSpaces(ArrayNode children) {
            if (children.isEmpty()) {
                return;
            }
            JsonNode first = children.get(0);
            if ("text".equals(first.path("type").asString(""))) {
                String text = first.path("text").asString().stripLeading();
                if (text.isEmpty()) {
                    children.remove(0);
                } else {
                    ((ObjectNode) first).put("text", text);
                }
            }
            if (children.isEmpty()) {
                return;
            }
            JsonNode last = children.get(children.size() - 1);
            if ("text".equals(last.path("type").asString(""))) {
                String text = last.path("text").asString().stripTrailing();
                if (text.isEmpty()) {
                    children.remove(children.size() - 1);
                } else {
                    ((ObjectNode) last).put("text", text);
                }
            }
        }
    }
}
