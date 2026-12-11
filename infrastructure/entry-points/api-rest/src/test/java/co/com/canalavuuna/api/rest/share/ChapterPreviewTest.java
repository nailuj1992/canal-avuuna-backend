package co.com.canalavuuna.api.rest.share;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class ChapterPreviewTest {

    @Test
    void takesTheTextAcrossBlocksAndTheFirstImage() {
        ChapterPreview preview = ChapterPreview.of(JsonMapper.builder().build().readTree("""
                {"type":"doc","content":[
                 {"type":"paragraph","content":[{"type":"text","text":"Primero."}]},
                 {"type":"image","attrs":{"src":"https://x/a.webp"}},
                 {"type":"paragraph","content":[{"type":"text","text":"Segundo."}]},
                 {"type":"image","attrs":{"src":"https://x/b.webp"}}]}
                """));

        assertThat(preview.excerpt()).isEqualTo("Primero. Segundo.");
        assertThat(preview.imageUrl()).isEqualTo("https://x/a.webp");
    }

    @Test
    void cutsLongTextAtAWord() {
        String cut = ChapterPreview.cut("palabra ".repeat(60));

        assertThat(cut).endsWith("palabra…").hasSizeLessThanOrEqualTo(ChapterPreview.MAX_EXCERPT + 1);
    }
}
