package co.com.canalavuuna.api.rest.story;

import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.ChapterStatus;
import co.com.canalavuuna.model.story.StoryExport;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** Un relato entero en Markdown: "#" relato, "##" prologo/libro/epilogo, "###" capitulo. */
public final class StoryMarkdownExport {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'")
            .withZone(ZoneOffset.UTC);
    private static final String[] ROMAN = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
    private static final int[] VALUES = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};

    private StoryMarkdownExport() {
    }

    public static String render(StoryExport export, Instant now) {
        StringBuilder out = new StringBuilder();
        out.append("# ").append(export.story().getTitle()).append("\n\n");
        if (export.story().getDescription() != null) {
            out.append(export.story().getDescription()).append("\n\n");
        }
        out.append("<!-- Exportado el ").append(DATE.format(now)).append(" -->\n\n");
        int bookNumber = 0;
        for (StoryExport.Part part : export.parts()) {
            String label = switch (part.book().getKind()) {
                case PROLOGUE -> "Prólogo";
                case EPILOGUE -> "Epílogo";
                case BOOK -> "Libro " + roman(++bookNumber);
            };
            out.append("## ").append(label).append(": ").append(part.book().getTitle()).append("\n\n");
            if (part.book().getDescription() != null) {
                out.append('*').append(part.book().getDescription()).append("*\n\n");
            }
            for (Chapter chapter : part.chapters()) {
                out.append("### ").append(chapter.getTitle()).append("\n\n");
                String status = status(chapter, now);
                if (status != null) {
                    out.append("<!-- ").append(status).append(" -->\n\n");
                }
                out.append(body(chapter)).append('\n');
            }
        }
        return out.toString().strip() + "\n";
    }

    /** Nombre del archivo: el slug del relato, que ya es seguro para una cabecera. */
    public static String fileName(StoryExport export) {
        return export.story().getSlug() + ".md";
    }

    private static String status(Chapter chapter, Instant now) {
        ChapterStatus status = chapter.statusAt(now);
        return switch (status) {
            case DRAFT -> "Borrador";
            case SCHEDULED -> "Programado para " + DATE.format(chapter.getPublishAt());
            case PUBLISHED -> null;
        };
    }

    private static String body(Chapter chapter) {
        try {
            return TiptapMarkdown.toMarkdown(JSON.readTree(chapter.getContent()));
        } catch (JacksonException e) {
            return "";
        }
    }

    static String roman(int number) {
        StringBuilder out = new StringBuilder();
        int rest = number;
        for (int i = 0; i < VALUES.length; i++) {
            while (rest >= VALUES[i]) {
                out.append(ROMAN[i]);
                rest -= VALUES[i];
            }
        }
        return out.toString();
    }
}
