package co.com.canalavuuna.api.rest.share;

import co.com.canalavuuna.api.rest.auth.FrontendUrls;
import co.com.canalavuuna.model.story.BookWithChapters;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.PublishedChapter;
import co.com.canalavuuna.model.story.StoryWithBooks;
import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.usecase.story.ReadStoriesUseCase;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.Objects;

import static org.springframework.web.util.HtmlUtils.htmlEscape;

/**
 * Lo que leen los bots de Discord, X o WhatsApp al compartir un enlace: no ejecutan JavaScript, asi que la SPA no les
 * da titulo ni imagen. {@code /share/<relato>/<libro>/<capitulo>} devuelve un HTML minimo con Open Graph y manda a las
 * personas al lector del front. {@code /sitemap.xml} lista las paginas publicas del front para los buscadores.
 * Solo contenido publicado: lo demas redirige al indice de relatos.
 */
@RestController
public class ShareController {

    static final String SITE_NAME = "Avuuna & Náiluj";
    private static final Duration CACHE = Duration.ofMinutes(5);

    private final ReadStoriesUseCase read;
    private final FrontendUrls front;
    private final JsonMapper json = JsonMapper.builder().build();

    public ShareController(ReadStoriesUseCase read, FrontendUrls front) {
        this.read = read;
        this.front = front;
    }

    @GetMapping(value = "/share/{storySlug}/{bookSlug}/{chapterSlug}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> chapter(@PathVariable("storySlug") String storySlug,
                                          @PathVariable("bookSlug") String bookSlug,
                                          @PathVariable("chapterSlug") String chapterSlug) {
        PublishedChapter found;
        try {
            found = read.chapter(storySlug, bookSlug, chapterSlug);
        } catch (BusinessException e) {
            return notFound();
        }
        ChapterPreview preview = preview(found.chapter().getContent());
        String url = front.base() + "/relatos/" + found.story().getSlug() + "/" + found.book().getSlug() + "/"
                + found.chapter().getSlug();
        String title = found.chapter().getTitle() + " · " + found.story().getTitle();
        String description = preview.excerpt().isEmpty() ? found.book().getTitle() : preview.excerpt();
        String image = preview.imageUrl() != null ? preview.imageUrl() : defaultImage();
        return page(title, description, url, image, "article", found.chapter().getPublishAt(),
                preview.imageUrl() != null);
    }

    @GetMapping(value = "/share/{storySlug}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> story(@PathVariable("storySlug") String storySlug) {
        StoryWithBooks found;
        try {
            found = read.story(storySlug);
        } catch (BusinessException e) {
            return notFound();
        }
        String description = found.story().getDescription() != null ? found.story().getDescription()
                : "Relatos de " + SITE_NAME;
        return page(found.story().getTitle(), description, front.base() + "/relatos/" + found.story().getSlug(),
                defaultImage(), "website", null, false);
    }

    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> sitemap() {
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        url(xml, front.base() + "/", null);
        url(xml, front.base() + "/videos", null);
        url(xml, front.base() + "/clips", null);
        url(xml, front.base() + "/relatos", null);
        for (StoryWithBooks story : read.index()) {
            String storyUrl = front.base() + "/relatos/" + story.story().getSlug();
            url(xml, storyUrl, story.books().stream().flatMap(b -> b.chapters().stream())
                    .map(ChapterSummary::updatedAt).filter(Objects::nonNull).max(Comparator.naturalOrder())
                    .orElse(null));
            for (BookWithChapters book : story.books()) {
                for (ChapterSummary chapter : book.chapters()) {
                    url(xml, storyUrl + "/" + book.book().getSlug() + "/" + chapter.slug(), chapter.updatedAt());
                }
            }
        }
        xml.append("</urlset>\n");
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .contentType(MediaType.APPLICATION_XML).body(xml.toString());
    }

    private static void url(StringBuilder xml, String loc, Instant lastModified) {
        xml.append("  <url><loc>").append(htmlEscape(loc)).append("</loc>");
        if (lastModified != null) {
            xml.append("<lastmod>").append(lastModified.toString(), 0, 10).append("</lastmod>");
        }
        xml.append("</url>\n");
    }

    private ChapterPreview preview(String content) {
        try {
            return ChapterPreview.of(json.readTree(content));
        } catch (JacksonException e) {
            return new ChapterPreview("", null);
        }
    }

    private String defaultImage() {
        return front.base() + "/og-image.jpg";
    }

    private ResponseEntity<String> notFound() {
        return ResponseEntity.status(302).location(URI.create(front.base() + "/relatos"))
                .cacheControl(CacheControl.noStore()).build();
    }

    /** Todo valor va escapado: los titulos y el texto los escribe el administrador, pero igual son datos. */
    private ResponseEntity<String> page(String title, String description, String url, String image, String type,
                                        Instant publishedAt, boolean largeImage) {
        String t = htmlEscape(title, "UTF-8");
        String d = htmlEscape(description, "UTF-8");
        String u = htmlEscape(url, "UTF-8");
        String i = htmlEscape(image, "UTF-8");
        String html = "<!doctype html>\n<html lang=\"es\">\n<head>\n<meta charset=\"utf-8\">\n"
                + "<title>" + t + "</title>\n"
                + "<meta name=\"description\" content=\"" + d + "\">\n"
                + "<link rel=\"canonical\" href=\"" + u + "\">\n"
                + "<meta property=\"og:site_name\" content=\"" + htmlEscape(SITE_NAME, "UTF-8") + "\">\n"
                + "<meta property=\"og:locale\" content=\"es_ES\">\n"
                + "<meta property=\"og:type\" content=\"" + type + "\">\n"
                + "<meta property=\"og:title\" content=\"" + t + "\">\n"
                + "<meta property=\"og:description\" content=\"" + d + "\">\n"
                + "<meta property=\"og:url\" content=\"" + u + "\">\n"
                + "<meta property=\"og:image\" content=\"" + i + "\">\n"
                + (publishedAt != null ? "<meta property=\"article:published_time\" content=\"" + publishedAt
                + "\">\n" : "")
                + "<meta name=\"twitter:card\" content=\"" + (largeImage ? "summary_large_image" : "summary")
                + "\">\n"
                + "<meta name=\"robots\" content=\"noindex\">\n"
                + "<meta http-equiv=\"refresh\" content=\"0; url=" + u + "\">\n"
                + "</head>\n<body>\n<p><a href=\"" + u + "\">" + t + "</a></p>\n</body>\n</html>\n";
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(CACHE).cachePublic())
                .header(HttpHeaders.CONTENT_LANGUAGE, "es")
                .contentType(new MediaType("text", "html", java.nio.charset.StandardCharsets.UTF_8)).body(html);
    }
}
