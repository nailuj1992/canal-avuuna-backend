package co.com.canalavuuna.model.discord;

import co.com.canalavuuna.model.story.ChapterBatchRelease;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class MessageTemplateTest {

    private static final String LINK = "https://front.test/share/saga/libro-1/cap-0";

    private static String render(List<String> titles) {
        ChapterBatchRelease batch = new ChapterBatchRelease("Saga", "Libro uno", titles, LINK);
        return MessageTemplate.defaultFor(MessageKind.CHAPTER_BATCH).render(batch.variables()).content();
    }

    @Test
    void eachChapterIsEscapedOnItsOwnLine() {
        assertThat(render(List.of("El *fin*", "Otra\nlínea"))).isEqualTo(
                "📖 2 capítulos nuevos de **Saga** · Libro uno\n- El \\*fin\\*\n- Otra línea\n" + LINK);
    }

    @Test
    void aLongListIsShortenedSoTheLinkIsNeverCut() {
        List<String> titles = IntStream.range(0, 120).mapToObj(i -> "Un título bastante largo número " + i).toList();

        String content = render(titles);

        assertThat(content).hasSizeLessThanOrEqualTo(MessageTemplate.MAX_MESSAGE)
                .startsWith("📖 120 capítulos nuevos").endsWith("más\n" + LINK)
                .contains("- Un título bastante largo número 0\n");
        int shown = (int) content.lines().filter(l -> l.startsWith("- Un título")).count();
        assertThat(content).contains("- … y " + (120 - shown) + " más");
    }

    @Test
    void otherKindsIgnoreLineBreaksInValues() {
        MessageTemplate chapter = MessageTemplate.defaultFor(MessageKind.CHAPTER);
        assertThat(chapter.render(java.util.Map.of("relato", "A", "libro", "B", "capitulo", "uno\ndos",
                "enlace", LINK)).content()).contains("## uno dos\n");
    }
}
