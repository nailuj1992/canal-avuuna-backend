package co.com.canalavuuna.api.rest.story;

import co.com.canalavuuna.model.story.exceptions.InvalidStoryException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TiptapDocumentTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final String PREFIX = "https://abc.supabase.co/storage/v1/object/public/story-images/";

    private static JsonNode json(String text) {
        return MAPPER.readTree(text.replace('\'', '"'));
    }

    @Test
    void countsWordsInNestedContent() {
        JsonNode doc = json("{'type':'doc','content':[{'type':'heading','attrs':{'level':2},'content':["
                + "{'type':'text','text':'Las cenizas'}]},{'type':'paragraph','attrs':{'textAlign':'justify'},"
                + "'content':[{'type':'text','text':'Avuuna miró el horizonte, ','marks':[{'type':'italic'}]},"
                + "{'type':'hardBreak'},{'type':'text','text':'y sonrió — al fin.'}]},{'type':'horizontalRule'}]}");

        assertThat(TiptapDocument.validateAndCountWords(doc, PREFIX)).isEqualTo(10);
    }

    /** Salida real del editor del panel con todos sus formatos (capturada del navegador). */
    @Test
    void acceptsEverythingTheAdminEditorProduces() throws Exception {
        try (var in = getClass().getResourceAsStream("/tiptap-editor-sample.json")) {
            assertThat(TiptapDocument.validateAndCountWords(MAPPER.readTree(in), PREFIX)).isEqualTo(11);
        }
    }

    @Test
    void emptyDocumentHasNoWords() {
        assertThat(TiptapDocument.validateAndCountWords(json("{'type':'doc','content':[{'type':'paragraph'}]}"), PREFIX))
                .isZero();
    }

    @Test
    void rejectsUnknownNodesMarksAndAttributes() {
        assertThatThrownBy(() -> TiptapDocument.validateAndCountWords(json(
                "{'type':'doc','content':[{'type':'image','attrs':{'src':'x'}}]}"), PREFIX))
                .isInstanceOf(InvalidStoryException.class);
        assertThatThrownBy(() -> TiptapDocument.validateAndCountWords(json(
                "{'type':'doc','content':[{'type':'paragraph','content':[{'type':'text','text':'a',"
                        + "'marks':[{'type':'link','attrs':{'href':'javascript:x'}}]}]}]}"), PREFIX))
                .isInstanceOf(InvalidStoryException.class);
        assertThatThrownBy(() -> TiptapDocument.validateAndCountWords(json(
                "{'type':'doc','content':[{'type':'paragraph','attrs':{'style':'x'}}]}"), PREFIX))
                .isInstanceOf(InvalidStoryException.class);
        assertThatThrownBy(() -> TiptapDocument.validateAndCountWords(json(
                "{'type':'doc','content':[{'type':'heading','attrs':{'level':1}}]}"), PREFIX))
                .isInstanceOf(InvalidStoryException.class);
        assertThatThrownBy(() -> TiptapDocument.validateAndCountWords(json("{'type':'paragraph'}"), PREFIX))
                .isInstanceOf(InvalidStoryException.class);
    }

    @Test
    void acceptsOwnImagesWithLayoutAndRejectsForeignOnes() {
        String own = "{'type':'doc','content':[{'type':'image','attrs':{'src':'" + PREFIX
                + "chapters/2026/0190a-b.webp','alt':'Avuuna','align':'right','width':40}},"
                + "{'type':'paragraph','content':[{'type':'text','text':'texto al lado'}]}]}";
        assertThat(TiptapDocument.validateAndCountWords(json(own), PREFIX)).isEqualTo(3);

        assertThatThrownBy(() -> TiptapDocument.validateAndCountWords(json(own), null))
                .isInstanceOf(InvalidStoryException.class);
        for (String bad : new String[]{
                "{'type':'image','attrs':{'src':'https://evil.example/x.png'}}",
                "{'type':'image','attrs':{'src':'" + PREFIX + "../../other/x.png'}}",
                "{'type':'image','attrs':{'src':'javascript:alert(1)'}}",
                "{'type':'image','attrs':{'src':'" + PREFIX + "a.png','align':'float'}}",
                "{'type':'image','attrs':{'src':'" + PREFIX + "a.png','width':5}}",
                "{'type':'image','attrs':{'src':'" + PREFIX + "a.png','onerror':'x'}}"}) {
            assertThatThrownBy(() -> TiptapDocument.validateAndCountWords(json("{'type':'doc','content':[" + bad + "]}"),
                    PREFIX)).as(bad).isInstanceOf(InvalidStoryException.class);
        }
    }
}
