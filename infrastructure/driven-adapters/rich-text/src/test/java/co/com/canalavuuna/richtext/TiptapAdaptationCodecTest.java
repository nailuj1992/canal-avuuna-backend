package co.com.canalavuuna.richtext;

import co.com.canalavuuna.model.adaptation.AdaptationBatch;
import co.com.canalavuuna.model.adaptation.AdaptationReply;
import co.com.canalavuuna.model.adaptation.AdaptationUnit;
import co.com.canalavuuna.model.adaptation.RebuiltDocument;
import co.com.canalavuuna.model.adaptation.SegmentedDocument;
import co.com.canalavuuna.model.adaptation.exceptions.InvalidMarkupException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TiptapAdaptationCodecTest {

    private static final String DOC = """
            {"type":"doc","content":[
              {"type":"heading","attrs":{"level":2,"textAlign":"center"},"content":[{"type":"text","text":"Capítulo uno"}]},
              {"type":"paragraph","content":[
                {"type":"text","text":"Dijo "},
                {"type":"text","marks":[{"type":"italic"},{"type":"bold"}],"text":"basta"},
                {"type":"hardBreak"},
                {"type":"text","text":"y 2 < 3 & más"}]},
              {"type":"paragraph"},
              {"type":"horizontalRule"},
              {"type":"bulletList","content":[{"type":"listItem","content":[
                {"type":"paragraph","content":[{"type":"text","text":"Un punto"}]}]}]},
              {"type":"blockquote","content":[
                {"type":"paragraph","content":[{"type":"text","marks":[{"type":"underline"}],"text":"Una cita"}]}]},
              {"type":"image","attrs":{"src":"https://x/img.png","alt":"Mapa de Argus","width":50}}
            ]}""";

    private final TiptapAdaptationCodec codec = new TiptapAdaptationCodec();
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void segmentsTextBlocksKeepingMarksAndSceneBreaks() {
        SegmentedDocument doc = codec.segment(DOC);

        assertThat(doc.units()).extracting(AdaptationUnit::kind).containsExactly(AdaptationUnit.Kind.HEADING,
                AdaptationUnit.Kind.PARAGRAPH, AdaptationUnit.Kind.LIST_ITEM, AdaptationUnit.Kind.QUOTE,
                AdaptationUnit.Kind.IMAGE_ALT);
        assertThat(doc.units()).extracting(AdaptationUnit::markup).containsExactly("Capítulo uno",
                "Dijo <b><i>basta</i></b><br/>y 2 &lt; 3 &amp; más", "Un punto", "<u>Una cita</u>",
                "Mapa de Argus");
        assertThat(doc.units()).extracting(AdaptationUnit::sceneStart).containsExactly(true, false, true, false,
                false);
        assertThat(doc.signature()).isEqualTo("HEADING,PARAGRAPH,LIST_ITEM,QUOTE,IMAGE_ALT");
    }

    @Test
    void rebuildsAValidDocumentWithTheSameStructureAndAttributes() {
        Map<String, String> adapted = Map.of("u1", "Chapter one", "u2", "He said <b><i>enough</i></b><br/>and 2 &lt; 3",
                "u3", "A point", "u4", "<u>A quote</u>", "u5", "Map of Argus");

        RebuiltDocument rebuilt = codec.rebuild(DOC, adapted);
        JsonNode root = json.readTree(rebuilt.json());
        JsonNode content = root.path("content");

        assertThat(content).hasSize(7);
        assertThat(content.get(0).path("attrs").path("level").asInt()).isEqualTo(2);
        assertThat(content.get(0).path("attrs").path("textAlign").asString()).isEqualTo("center");
        assertThat(content.get(0).path("content").get(0).path("text").asString()).isEqualTo("Chapter one");
        JsonNode paragraph = content.get(1).path("content");
        assertThat(paragraph.get(0).path("text").asString()).isEqualTo("He said ");
        assertThat(paragraph.get(1).path("text").asString()).isEqualTo("enough");
        assertThat(paragraph.get(1).path("marks")).extracting(m -> m.path("type").asString())
                .containsExactlyInAnyOrder("bold", "italic");
        assertThat(paragraph.get(2).path("type").asString()).isEqualTo("hardBreak");
        assertThat(paragraph.get(3).path("text").asString()).isEqualTo("and 2 < 3");
        assertThat(content.get(2).path("type").asString()).isEqualTo("paragraph");
        assertThat(content.get(3).path("type").asString()).isEqualTo("horizontalRule");
        assertThat(content.get(6).path("attrs").path("src").asString()).isEqualTo("https://x/img.png");
        assertThat(content.get(6).path("attrs").path("width").asInt()).isEqualTo(50);
        assertThat(content.get(6).path("attrs").path("alt").asString()).isEqualTo("Map of Argus");
        assertThat(rebuilt.wordCount()).isEqualTo(12);
        // Y el resultado vuelve a segmentarse igual
        assertThat(codec.segment(rebuilt.json()).signature()).isEqualTo(codec.segment(DOC).signature());
    }

    @Test
    void rebuildFailsIfAUnitIsMissing() {
        Map<String, String> adapted = new HashMap<>(Map.of("u1", "a", "u2", "b", "u3", "c", "u4", "d"));
        assertThatThrownBy(() -> codec.rebuild(DOC, adapted)).isInstanceOf(InvalidMarkupException.class)
                .hasMessageContaining("u5");
    }

    @Test
    void rejectsUnknownUnbalancedOrNestedMarkup() {
        codec.validateMarkup("<b>ok</b> <i>fine <u>nested ok</u></i><br/>");
        for (String bad : List.of("<script>x</script>", "<b>open", "</i>", "<b><i>x</b></i>", "<b><b>x</b></b>",
                "2 < 3")) {
            assertThatThrownBy(() -> codec.validateMarkup(bad)).as(bad).isInstanceOf(InvalidMarkupException.class);
        }
        assertThat(codec.plainText("<b>a</b> &amp; b<br/>c")).isEqualTo("a & b\nc");
    }

    private AdaptationBatch batch(String title, AdaptationUnit... units) {
        return new AdaptationBatch("Avuuna", "Libro", title, List.of(units), List.of(), List.of(), List.of());
    }

    @Test
    void encodesTheBatchAndDecodesAValidReplyEvenInsideAFence() {
        AdaptationUnit u1 = new AdaptationUnit("u1", AdaptationUnit.Kind.PARAGRAPH, "Hola <b>mundo</b>", true);
        AdaptationUnit u2 = new AdaptationUnit("u2", AdaptationUnit.Kind.IMAGE_ALT, "Mapa", false);
        AdaptationBatch batch = batch("El viaje", u1, u2);

        JsonNode encoded = json.readTree(codec.encodeBatch(batch));
        assertThat(encoded.path("chapterTitle").asString()).isEqualTo("El viaje");
        assertThat(encoded.path("units").get(0).path("text").asString()).isEqualTo("Hola <b>mundo</b>");

        AdaptationReply reply = codec.decodeReply("""
                ```json
                {"title":"The journey","units":[{"id":"u1","text":"Hello <b>world</b>"},{"id":"u2","text":"<b>Map</b>"}]}
                ```""", batch);
        assertThat(reply.title()).isEqualTo("The journey");
        assertThat(reply.units()).containsEntry("u1", "Hello <b>world</b>").containsEntry("u2", "Map");
    }

    @Test
    void rejectsRepliesThatDoNotFollowTheRules() {
        AdaptationUnit u1 = new AdaptationUnit("u1", AdaptationUnit.Kind.PARAGRAPH, "Hola", true);
        AdaptationUnit longOne = new AdaptationUnit("u2", AdaptationUnit.Kind.PARAGRAPH, "palabra ".repeat(40), false);
        AdaptationBatch batch = batch(null, u1, longOne);
        String ok = "{\"id\":\"u2\",\"text\":\"" + "word ".repeat(40) + "\"}";

        // La respuesta entera no sirve
        List<String> bad = List.of(
                "no json",
                "{\"units\":[{\"id\":\"u1\",\"text\":\"Hi\"}," + ok + ",{\"id\":\"u9\",\"text\":\"x\"}]}", // id extra
                "{\"units\":[{\"id\":\"u1\",\"text\":\"Hi\"},{\"id\":\"u1\",\"text\":\"Hi\"}]}");      // repetido
        for (String reply : bad) {
            assertThatThrownBy(() -> codec.decodeReply(reply, batch)).as(reply)
                    .isInstanceOf(InvalidMarkupException.class);
        }
        // Un fragmento que falta o no cumple: los demas se aceptan y ese queda como problema (se vuelve a pedir)
        Map<String, String> partial = Map.of(
                "{\"units\":[{\"id\":\"u1\",\"text\":\"Hi\"}]}", "missing unit u2",
                "{\"units\":[{\"id\":\"u1\",\"text\":\"  \"}," + ok + "]}", "empty",
                "{\"units\":[{\"id\":\"u1\",\"text\":\"<em>Hi</em>\"}," + ok + "]}", "unknown tag",
                "{\"units\":[{\"id\":\"u1\",\"text\":\"Hi\"},{\"id\":\"u2\",\"text\":\"In short.\"}]}", "summarized");
        partial.forEach((reply, problem) -> {
            AdaptationReply decoded = codec.decodeReply(reply, batch);
            assertThat(decoded.complete()).as(reply).isFalse();
            assertThat(decoded.units()).as(reply).hasSize(1);
            assertThat(decoded.problems()).as(reply).hasSize(1);
            assertThat(decoded.problems().values().iterator().next()).as(reply).contains(problem);
        });
        AdaptationReply good = codec.decodeReply("{\"units\":[{\"id\":\"u1\",\"text\":\"Hi\"}," + ok + "]}", batch);
        assertThat(good.units()).hasSize(2);
        assertThat(good.complete()).isTrue();

        AdaptationBatch withTitle = batch("Título", u1);
        assertThatThrownBy(() -> codec.decodeReply("{\"units\":[{\"id\":\"u1\",\"text\":\"Hi\"}]}", withTitle))
                .isInstanceOf(InvalidMarkupException.class).hasMessageContaining("title");
    }

    @Test
    void fieldsRoundTripAsAFlatJsonObject() {
        String encoded = codec.encodeFields(java.util.Map.of("title", "Las \"cenizas\""));
        assertThat(encoded).isEqualTo("{\"title\":\"Las \\\"cenizas\\\"\"}");
        assertThat(codec.decodeFields("```json\n{\"title\":\"The Ashes\",\"description\":null,\"n\":1}\n```"))
                .containsExactly(java.util.Map.entry("title", "The Ashes"));
        assertThatThrownBy(() -> codec.decodeFields("[1]"))
                .isInstanceOf(co.com.canalavuuna.model.adaptation.exceptions.InvalidMarkupException.class);
        assertThatThrownBy(() -> codec.decodeFields("not json"))
                .isInstanceOf(co.com.canalavuuna.model.adaptation.exceptions.InvalidMarkupException.class);
    }
}
