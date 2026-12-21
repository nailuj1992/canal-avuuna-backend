package co.com.canalavuuna.api.rest.share;

import co.com.canalavuuna.api.rest.auth.FrontendUrls;
import co.com.canalavuuna.model.adaptation.AdaptationLocale;
import co.com.canalavuuna.model.adaptation.ContentLocalization;
import co.com.canalavuuna.model.adaptation.LocalizedText;
import co.com.canalavuuna.model.adaptation.PublishedAdaptation;
import co.com.canalavuuna.model.story.BookWithChapters;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.PublishedChapter;
import co.com.canalavuuna.model.story.StoryWithBooks;
import co.com.canalavuuna.model.exception.BusinessException;
import co.com.canalavuuna.usecase.adaptation.ReadAdaptationsUseCase;
import co.com.canalavuuna.usecase.story.ReadStoriesUseCase;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.springframework.web.util.HtmlUtils.htmlEscape;

/**
 * Lo que leen los bots de Discord, X o WhatsApp al compartir un enlace: no ejecutan JavaScript, asi que la SPA no les
 * da titulo ni imagen. {@code /share/<relato>/<libro>/<capitulo>} devuelve un HTML minimo con Open Graph y manda a las
 * personas al lector del front. {@code /sitemap.xml} lista las paginas publicas del front para los buscadores.
 * Solo contenido publicado: lo demas redirige al indice de relatos. {@code ?lang=en}: la version en ingles (titulos
 * y texto traducidos y publicados; lo que no lo este, en español) y el enlace del front con ese idioma.
 */
@RestController
public class ShareController {

    static final String SITE_NAME = "Avuuna & Náiluj";
    private static final Duration CACHE = Duration.ofMinutes(5);

    /** Idiomas en que existe la pagina de un relato. */
    private static final List<String> LOCALES = List.of(AdaptationLocale.SOURCE, AdaptationLocale.TARGETS.getFirst());

    private final ReadStoriesUseCase read;
    private final ReadAdaptationsUseCase adaptations;
    private final FrontendUrls front;
    private final JsonMapper json = JsonMapper.builder().build();

    public ShareController(ReadStoriesUseCase read, ReadAdaptationsUseCase adaptations, FrontendUrls front) {
        this.read = read;
        this.adaptations = adaptations;
        this.front = front;
    }

    @GetMapping(value = "/share/{storySlug}/{bookSlug}/{chapterSlug}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> chapter(@PathVariable("storySlug") String storySlug,
                                          @PathVariable("bookSlug") String bookSlug,
                                          @PathVariable("chapterSlug") String chapterSlug,
                                          @RequestParam(name = "lang", required = false) String lang) {
        PublishedChapter found;
        try {
            found = read.chapter(storySlug, bookSlug, chapterSlug);
        } catch (BusinessException e) {
            return notFound();
        }
        Optional<String> target = ReadAdaptationsUseCase.requestedTarget(lang);
        Optional<PublishedAdaptation> adapted = target.flatMap(t -> adaptations.findPublished(found.chapter(), t));
        ContentLocalization localization = adaptations.localization(target.orElse(null),
                List.of(found.story().getId()), List.of(found.book().getId()), List.of());
        ChapterPreview preview = preview(adapted.map(PublishedAdaptation::content)
                .orElse(found.chapter().getContent()));
        String path = "/relatos/" + found.story().getSlug() + "/" + found.book().getSlug() + "/"
                + found.chapter().getSlug();
        String chapterTitle = adapted.map(PublishedAdaptation::title).orElse(found.chapter().getTitle());
        String title = chapterTitle + " · " + localization.story(found.story()).title();
        String description = preview.excerpt().isEmpty() ? localization.book(found.book()).title()
                : preview.excerpt();
        String image = preview.imageUrl() != null ? preview.imageUrl() : defaultImage();
        // Solo hay version en ingles del capitulo si su adaptacion esta publicada (si no, seria el mismo texto).
        Alternates alternates = new Alternates(path, adaptations.availableLocales(found.chapter()));
        String locale = adapted.map(PublishedAdaptation::locale).orElse(AdaptationLocale.SOURCE);
        return page(new Page(title, description, alternates.url(locale), image, "article",
                found.chapter().getPublishAt(), preview.imageUrl() != null, locale, alternates));
    }

    @GetMapping(value = "/share/{storySlug}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> story(@PathVariable("storySlug") String storySlug,
                                        @RequestParam(name = "lang", required = false) String lang) {
        StoryWithBooks found;
        try {
            found = read.story(storySlug);
        } catch (BusinessException e) {
            return notFound();
        }
        Optional<String> target = ReadAdaptationsUseCase.requestedTarget(lang);
        ContentLocalization localization = adaptations.localization(target.orElse(null),
                List.of(found.story().getId()), List.of(), List.of());
        LocalizedText text = localization.story(found.story());
        String description = text.description() != null ? text.description()
                : (target.isPresent() ? "Stories by " : "Relatos de ") + SITE_NAME;
        // La pagina del relato existe en los dos idiomas (al menos la interfaz cambia).
        Alternates alternates = new Alternates("/relatos/" + found.story().getSlug(), LOCALES);
        String locale = target.orElse(AdaptationLocale.SOURCE);
        return page(new Page(text.title(), description, alternates.url(locale), defaultImage(), "website", null,
                false, locale, alternates));
    }

    /**
     * Paginas publicas del front para los buscadores. Las que existen en ingles (el relato y los capitulos con una
     * adaptacion publicada) van con sus alternativas {@code hreflang} (es, en y x-default = español).
     */
    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> sitemap() {
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\" "
                + "xmlns:xhtml=\"http://www.w3.org/1999/xhtml\">\n");
        url(xml, front.base() + "/", null, null);
        url(xml, front.base() + "/videos", null, null);
        url(xml, front.base() + "/clips", null, null);
        url(xml, front.base() + "/relatos", null, null);
        List<StoryWithBooks> stories = read.index();
        Set<UUID> translated = adaptations.localization(AdaptationLocale.TARGETS.getFirst(), List.of(), List.of(),
                stories.stream().flatMap(s -> s.books().stream()).flatMap(b -> b.chapters().stream())
                        .map(ChapterSummary::id).toList()).chapterTitles().keySet();
        for (StoryWithBooks story : stories) {
            String storyPath = "/relatos/" + story.story().getSlug();
            Instant storyModified = story.books().stream().flatMap(b -> b.chapters().stream())
                    .map(ChapterSummary::updatedAt).filter(Objects::nonNull).max(Comparator.naturalOrder())
                    .orElse(null);
            urls(xml, new Alternates(storyPath, LOCALES), storyModified);
            for (BookWithChapters book : story.books()) {
                for (ChapterSummary chapter : book.chapters()) {
                    String path = storyPath + "/" + book.book().getSlug() + "/" + chapter.slug();
                    urls(xml, new Alternates(path, translated.contains(chapter.id()) ? LOCALES
                            : List.of(AdaptationLocale.SOURCE)), chapter.updatedAt());
                }
            }
        }
        xml.append("</urlset>\n");
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .contentType(MediaType.APPLICATION_XML).body(xml.toString());
    }

    /** Una entrada por idioma, cada una con todas las alternativas (lo que piden los buscadores). */
    private static void urls(StringBuilder xml, Alternates alternates, Instant lastModified) {
        for (String locale : alternates.locales()) {
            url(xml, alternates.url(locale), lastModified, alternates.locales().size() > 1 ? alternates : null);
        }
    }

    private static void url(StringBuilder xml, String loc, Instant lastModified, Alternates alternates) {
        xml.append("  <url><loc>").append(htmlEscape(loc)).append("</loc>");
        if (lastModified != null) {
            xml.append("<lastmod>").append(lastModified.toString(), 0, 10).append("</lastmod>");
        }
        if (alternates != null) {
            alternates.each((hreflang, href) -> xml.append("<xhtml:link rel=\"alternate\" hreflang=\"")
                    .append(hreflang).append("\" href=\"").append(htmlEscape(href)).append("\"/>"));
        }
        xml.append("</url>\n");
    }

    /**
     * Las URL del front de una pagina en cada idioma en que existe. El español es la URL de siempre (y x-default); el
     * resto lleva {@code ?lang=}, que el front usa para poner su selector de idioma.
     */
    private final class Alternates {
        private final String path;
        private final List<String> locales;

        Alternates(String path, List<String> locales) {
            this.path = path;
            this.locales = locales;
        }

        List<String> locales() {
            return locales;
        }

        String url(String locale) {
            return front.base() + path + (AdaptationLocale.SOURCE.equals(locale) ? "" : "?lang=" + locale);
        }

        void each(java.util.function.BiConsumer<String, String> link) {
            locales.forEach(locale -> link.accept(locale, url(locale)));
            link.accept("x-default", url(AdaptationLocale.SOURCE));
        }
    }

    private record Page(String title, String description, String url, String image, String type,
                        Instant publishedAt, boolean largeImage, String locale, Alternates alternates) {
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
    private ResponseEntity<String> page(Page page) {
        String t = htmlEscape(page.title(), "UTF-8");
        String d = htmlEscape(page.description(), "UTF-8");
        String u = htmlEscape(page.url(), "UTF-8");
        String i = htmlEscape(page.image(), "UTF-8");
        boolean english = "en".equals(page.locale());
        StringBuilder alternates = new StringBuilder();
        if (page.alternates().locales().size() > 1) {
            page.alternates().each((hreflang, href) -> alternates.append("<link rel=\"alternate\" hreflang=\"")
                    .append(hreflang).append("\" href=\"").append(htmlEscape(href, "UTF-8")).append("\">\n"));
        }
        String html = "<!doctype html>\n<html lang=\"" + page.locale() + "\">\n<head>\n<meta charset=\"utf-8\">\n"
                + "<title>" + t + "</title>\n"
                + "<meta name=\"description\" content=\"" + d + "\">\n"
                + "<link rel=\"canonical\" href=\"" + u + "\">\n"
                + alternates
                + "<meta property=\"og:site_name\" content=\"" + htmlEscape(SITE_NAME, "UTF-8") + "\">\n"
                + "<meta property=\"og:locale\" content=\"" + (english ? "en_US" : "es_ES") + "\">\n"
                + (page.alternates().locales().size() > 1
                ? "<meta property=\"og:locale:alternate\" content=\"" + (english ? "es_ES" : "en_US") + "\">\n" : "")
                + "<meta property=\"og:type\" content=\"" + page.type() + "\">\n"
                + "<meta property=\"og:title\" content=\"" + t + "\">\n"
                + "<meta property=\"og:description\" content=\"" + d + "\">\n"
                + "<meta property=\"og:url\" content=\"" + u + "\">\n"
                + "<meta property=\"og:image\" content=\"" + i + "\">\n"
                + (page.publishedAt() != null ? "<meta property=\"article:published_time\" content=\""
                + page.publishedAt() + "\">\n" : "")
                + "<meta name=\"twitter:card\" content=\"" + (page.largeImage() ? "summary_large_image" : "summary")
                + "\">\n"
                + "<meta name=\"robots\" content=\"noindex\">\n"
                + "<meta http-equiv=\"refresh\" content=\"0; url=" + u + "\">\n"
                + "</head>\n<body>\n<p><a href=\"" + u + "\">" + t + "</a></p>\n</body>\n</html>\n";
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(CACHE).cachePublic())
                .header(HttpHeaders.CONTENT_LANGUAGE, page.locale())
                .contentType(new MediaType("text", "html", java.nio.charset.StandardCharsets.UTF_8)).body(html);
    }
}
