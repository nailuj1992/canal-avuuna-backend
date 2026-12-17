package co.com.canalavuuna.richtext;

import co.com.canalavuuna.model.sync.BlockType;
import co.com.canalavuuna.model.sync.ContentFacts;
import co.com.canalavuuna.model.sync.ListInfo;
import co.com.canalavuuna.model.sync.ManuscriptBlock;
import co.com.canalavuuna.model.sync.ManuscriptRun;
import co.com.canalavuuna.model.sync.RenderedContent;
import co.com.canalavuuna.model.sync.SyncNotice;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TiptapRichTextCodecTest {

    private static final String PREFIX = "https://x.supabase.co/storage/v1/object/public/stories/";
    private static final String SHA = "a".repeat(64);
    private final TiptapRichTextCodec codec = new TiptapRichTextCodec();

    private static ManuscriptBlock block(int seq, BlockType type, List<ManuscriptRun> runs, String align,
                                         boolean quote, ListInfo list, Integer outline, String image,
                                         List<String> warnings) {
        return new ManuscriptBlock(seq, type, runs, null, null, outline, align, null, false, quote, list, image,
                image == null ? null : "Mapa", null, null, warnings);
    }

    private static ManuscriptBlock text(int seq, String text) {
        return ManuscriptBlock.paragraph(seq, text);
    }

    private RenderedContent render(List<ManuscriptBlock> blocks) {
        Map<String, String> urls = Map.of(SHA, PREFIX + "chapters/sync/" + SHA + ".png");
        return codec.render(blocks, urls::get, PREFIX);
    }

    @Test
    void rendersParagraphsWithFormatsAlignmentAndBreaks() {
        RenderedContent out = render(List.of(block(0, BlockType.PARAGRAPH, List.of(
                ManuscriptRun.plain("Era "), new ManuscriptRun("muy", true, false, false, false),
                new ManuscriptRun(" tarde", false, true, false, false), ManuscriptRun.plain("\nlinea dos")),
                "center", false, null, null, null, List.of()), text(1, "   "), text(2, "Fin.")));

        assertThat(out.json()).isEqualTo("{\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"attrs\":"
                + "{\"textAlign\":\"center\"},\"content\":[{\"type\":\"text\",\"text\":\"Era \"},{\"type\":\"text\","
                + "\"text\":\"muy\",\"marks\":[{\"type\":\"bold\"}]},{\"type\":\"text\",\"text\":\" tarde\",\"marks\":"
                + "[{\"type\":\"italic\"}]},{\"type\":\"hardBreak\"},{\"type\":\"text\",\"text\":\"linea dos\"}]},"
                + "{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":\"Fin.\"}]}]}");
        assertThat(out.wordCount()).isEqualTo(6);
        assertThat(out.plainText()).isEqualTo("Era muy tarde\nlinea dos\nFin.");
    }

    @Test
    void rendersListsQuotesHeadingsSceneBreaksAndImages() {
        RenderedContent out = render(List.of(
                text(0, "Antes."),
                text(1, "* * *"),
                block(2, BlockType.PARAGRAPH, List.of(ManuscriptRun.plain("Dijo el sabio")), null, true, null, null,
                        null, List.of()),
                block(3, BlockType.LIST_ITEM, List.of(ManuscriptRun.plain("uno")), null, false,
                        new ListInfo(true, 0, 1), null, null, List.of()),
                block(4, BlockType.LIST_ITEM, List.of(ManuscriptRun.plain("uno.a")), null, false,
                        new ListInfo(false, 1, null), null, null, List.of()),
                block(5, BlockType.LIST_ITEM, List.of(ManuscriptRun.plain("dos")), null, false,
                        new ListInfo(true, 0, 1), null, null, List.of()),
                block(6, BlockType.PARAGRAPH, List.of(ManuscriptRun.plain("Parte segunda")), null, false, null, 1,
                        null, List.of()),
                block(7, BlockType.IMAGE, List.of(), null, false, null, null, SHA, List.of()),
                block(8, BlockType.IMAGE, List.of(), null, false, null, null, "b".repeat(64), List.of()),
                block(9, BlockType.UNSUPPORTED, List.of(), null, false, null, null, null, List.of()),
                block(10, BlockType.PARAGRAPH, List.of(ManuscriptRun.plain("x")), null, false, null, null, null,
                        List.of("LINK_REMOVED", "<script>")),
                block(11, BlockType.SCENE_BREAK, List.of(), null, false, null, null, null, List.of())));

        assertThat(out.json())
                .contains("{\"type\":\"horizontalRule\"}")
                .contains("{\"type\":\"blockquote\",\"content\":[{\"type\":\"paragraph\"")
                .contains("{\"type\":\"orderedList\",\"content\":[{\"type\":\"listItem\",\"content\":[{\"type\":"
                        + "\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":\"uno\"}]},{\"type\":\"bulletList\"")
                .contains("{\"type\":\"heading\",\"attrs\":{\"level\":2}")
                .contains("\"src\":\"" + PREFIX + "chapters/sync/" + SHA + ".png\"")
                .doesNotContain("script")
                .endsWith("\"text\":\"x\"}]}]}");
        assertThat(out.imageSources()).containsExactly(PREFIX + "chapters/sync/" + SHA + ".png");
        assertThat(out.notices()).extracting(SyncNotice::code)
                .containsExactly("IMAGE_SKIPPED", "UNSUPPORTED_ELEMENT", "LINK_REMOVED");
    }

    @Test
    void emptyChapterIsAnEmptyDocument() {
        RenderedContent out = render(List.of(text(0, " "), block(1, BlockType.PAGE_BREAK, List.of(), null, false,
                null, null, null, List.of())));

        assertThat(out.json()).isEqualTo("{\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\"}]}");
        assertThat(out.wordCount()).isZero();
    }

    @Test
    void canonicalFormIgnoresWhatDoesNotShow() {
        String editor = "{\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"attrs\":{\"textAlign\":null},"
                + "\"content\":[{\"type\":\"text\",\"text\":\"Era  \"},{\"type\":\"text\",\"text\":\"tarde \"}]},"
                + "{\"type\":\"paragraph\"},{\"type\":\"image\",\"attrs\":{\"src\":\"" + PREFIX + "a.png\","
                + "\"alt\":null,\"align\":\"center\",\"width\":null}}]}";
        String imported = "{\"content\":[{\"content\":[{\"text\":\"Era tarde\",\"type\":\"text\"}],"
                + "\"type\":\"paragraph\",\"attrs\":{\"textAlign\":\"left\"}},{\"type\":\"image\",\"attrs\":"
                + "{\"src\":\"" + PREFIX + "a.png\"}}],\"type\":\"doc\"}";

        ContentFacts a = codec.inspect(editor);
        ContentFacts b = codec.inspect(imported);

        assertThat(a.canonical()).isEqualTo(b.canonical());
        assertThat(a.wordCount()).isEqualTo(2);
        assertThat(a.plainText()).isEqualTo("Era tarde");
        assertThat(a.imageSources()).containsExactly(PREFIX + "a.png");
    }

    @Test
    void canonicalFormSeesRealChanges() {
        String plain = "{\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\","
                + "\"text\":\"Era tarde\"}]}]}";
        String bold = plain.replace("\"text\":\"Era tarde\"", "\"text\":\"Era tarde\",\"marks\":[{\"type\":\"bold\"}]");
        String centered = plain.replace("\"paragraph\",", "\"paragraph\",\"attrs\":{\"textAlign\":\"center\"},");

        assertThat(codec.inspect(plain).canonical()).isNotEqualTo(codec.inspect(bold).canonical())
                .isNotEqualTo(codec.inspect(centered).canonical());
    }

    @Test
    void renderedTextIsUnchangedWhenInspected() {
        RenderedContent out = render(List.of(text(0, "Uno dos."), text(1, "Tres.")));

        ContentFacts facts = codec.inspect(out.json());
        assertThat(facts.wordCount()).isEqualTo(out.wordCount());
        assertThat(facts.plainText()).isEqualTo(out.plainText());
        assertThat(codec.inspect(out.json()).canonical()).isEqualTo(facts.canonical());
    }

    @Test
    void brokenDocumentsDoNotFail() {
        assertThat(codec.inspect("no es json").wordCount()).isZero();
        assertThat(codec.inspect(null).plainText()).isEmpty();
    }
}
