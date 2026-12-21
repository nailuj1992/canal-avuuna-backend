package co.com.canalavuuna.api.rest.story;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.api.rest.story.dto.PublicChapterResponse;
import co.com.canalavuuna.api.rest.story.dto.PublicStoryResponse;
import co.com.canalavuuna.api.rest.story.dto.PublicStorySummaryResponse;
import co.com.canalavuuna.model.adaptation.ContentLocalization;
import co.com.canalavuuna.model.adaptation.PublishedAdaptation;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.PublishedChapter;
import co.com.canalavuuna.model.story.StoryWithBooks;
import co.com.canalavuuna.usecase.adaptation.ReadAdaptationsUseCase;
import co.com.canalavuuna.model.story.exceptions.ChapterNotFoundException;
import co.com.canalavuuna.model.story.exceptions.StoryNotFoundException;
import co.com.canalavuuna.usecase.story.ReadStoriesUseCase;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/** Relatos publicados. Un capitulo programado aparece en menos de un minuto desde su hora (cache de 60 s). */
@RestController
@RequestMapping("/api/public/stories")
public class PublicStoriesController {

    private static final Pattern SLUG = Pattern.compile("[a-z0-9-]{1,80}");
    private static final CacheControl CACHE = CacheControl.maxAge(Duration.ofSeconds(60)).cachePublic();

    private final ReadStoriesUseCase readStories;
    private final ReadAdaptationsUseCase readAdaptations;

    public PublicStoriesController(ReadStoriesUseCase readStories, ReadAdaptationsUseCase readAdaptations) {
        this.readStories = readStories;
        this.readAdaptations = readAdaptations;
    }

    /**
     * {@code locale}: idioma del contenido que eligio el lector (el selector de idioma del sitio). Lo que no este
     * traducido y publicado en ese idioma se devuelve en el original español; un idioma no admitido = español. Va en la
     * URL (no en Accept-Language) para que cada idioma tenga su propia entrada en las caches.
     */
    @GetMapping
    public ResponseEntity<ResponseBuilder> index(@RequestParam(name = "locale", required = false) String locale) {
        List<StoryWithBooks> stories = readStories.index();
        ContentLocalization localization = readAdaptations.localization(locale,
                stories.stream().map(s -> s.story().getId()).toList(), List.of(), List.of());
        return cached(ResponseBuilder.success(stories.stream()
                .map(s -> PublicStorySummaryResponse.from(s, localization)).toList(), MessagesEnum.STORIES_FETCHED));
    }

    @GetMapping("/{storySlug}")
    public ResponseEntity<ResponseBuilder> story(@PathVariable("storySlug") String storySlug,
                                                 @RequestParam(name = "locale", required = false) String locale) {
        if (!SLUG.matcher(storySlug).matches()) {
            throw new StoryNotFoundException();
        }
        StoryWithBooks story = readStories.story(storySlug);
        ContentLocalization localization = readAdaptations.localization(locale, List.of(story.story().getId()),
                story.books().stream().map(b -> b.book().getId()).toList(),
                story.books().stream().flatMap(b -> b.chapters().stream()).map(ChapterSummary::id).toList());
        return cached(ResponseBuilder.success(PublicStoryResponse.from(story, localization),
                MessagesEnum.STORIES_FETCHED));
    }

    @GetMapping("/{storySlug}/{bookSlug}/{chapterSlug}")
    public ResponseEntity<ResponseBuilder> chapter(@PathVariable("storySlug") String storySlug,
                                                   @PathVariable("bookSlug") String bookSlug,
                                                   @PathVariable("chapterSlug") String chapterSlug,
                                                   @RequestParam(name = "locale", required = false) String locale) {
        if (!SLUG.matcher(storySlug).matches() || !SLUG.matcher(bookSlug).matches()
                || !SLUG.matcher(chapterSlug).matches()) {
            throw new ChapterNotFoundException();
        }
        // El original tiene que estar publicado (si no, 404 como siempre). Si no hay adaptacion publicada al idioma
        // pedido, se devuelve el original (locale = "es"): el lector nunca se queda sin el capitulo.
        PublishedChapter chapter = readStories.chapter(storySlug, bookSlug, chapterSlug);
        List<String> locales = readAdaptations.availableLocales(chapter.chapter());
        ContentLocalization localization = readAdaptations.localization(locale, List.of(chapter.story().getId()),
                ids(chapter.book().getId(), linkBook(chapter.previous()), linkBook(chapter.next())),
                ids(linkChapter(chapter.previous()), linkChapter(chapter.next())));
        Optional<PublishedAdaptation> adapted = ReadAdaptationsUseCase.requestedTarget(locale)
                .flatMap(target -> readAdaptations.findPublished(chapter.chapter(), target));
        PublicChapterResponse body = adapted
                .map(a -> PublicChapterResponse.adapted(chapter, a, locales, localization))
                .orElseGet(() -> PublicChapterResponse.from(chapter, locales, localization));
        return cached(ResponseBuilder.success(body, MessagesEnum.CHAPTER_FETCHED));
    }

    private static UUID linkBook(PublishedChapter.ChapterLink link) {
        return link == null ? null : link.bookId();
    }

    private static UUID linkChapter(PublishedChapter.ChapterLink link) {
        return link == null ? null : link.chapterId();
    }

    private static List<UUID> ids(UUID... values) {
        return Arrays.stream(values).filter(Objects::nonNull).distinct().toList();
    }

    private static ResponseEntity<ResponseBuilder> cached(ResponseEntity<ResponseBuilder> response) {
        return ResponseEntity.status(response.getStatusCode()).cacheControl(CACHE).body(response.getBody());
    }
}
