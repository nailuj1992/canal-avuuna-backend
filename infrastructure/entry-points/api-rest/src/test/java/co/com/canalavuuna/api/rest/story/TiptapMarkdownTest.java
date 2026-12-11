package co.com.canalavuuna.api.rest.story;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class TiptapMarkdownTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static String md(String doc) {
        return TiptapMarkdown.toMarkdown(JSON.readTree(doc));
    }

    @Test
    void convertsEveryNodeTheEditorProduces() {
        String doc = """
                {"type":"doc","content":[
                 {"type":"heading","attrs":{"level":2},"content":[{"type":"text","text":"La prueba"}]},
                 {"type":"paragraph","content":[{"type":"text","text":"—Hola, "},
                   {"type":"text","marks":[{"type":"bold"}],"text":"Avuuna "},
                   {"type":"text","marks":[{"type":"italic"}],"text":"luz"},{"type":"hardBreak"},
                   {"type":"text","text":"fin * 2"}]},
                 {"type":"blockquote","content":[{"type":"paragraph","content":[{"type":"text","text":"Cita"}]}]},
                 {"type":"orderedList","attrs":{"start":3},"content":[
                   {"type":"listItem","content":[{"type":"paragraph","content":[{"type":"text","text":"a"}]}]},
                   {"type":"listItem","content":[{"type":"paragraph","content":[{"type":"text","text":"b"}]}]}]},
                 {"type":"horizontalRule"},
                 {"type":"image","attrs":{"src":"https://x.supabase.co/a.webp","alt":"Mapa","align":"right"}}]}
                """;

        assertThat(md(doc)).isEqualTo("""
                #### La prueba

                —Hola, **Avuuna** *luz*\s\s
                fin \\* 2

                > Cita

                3. a
                4. b

                * * *

                ![Mapa](https://x.supabase.co/a.webp)
                """);
    }

    @Test
    void romanNumbers() {
        assertThat(StoryMarkdownExport.roman(4)).isEqualTo("IV");
        assertThat(StoryMarkdownExport.roman(12)).isEqualTo("XII");
    }
}
