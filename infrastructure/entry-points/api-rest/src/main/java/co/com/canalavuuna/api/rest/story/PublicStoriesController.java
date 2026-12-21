package co.com.canalavuuna.api.rest.story;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.api.rest.story.dto.PublicChapterResponse;
import co.com.canalavuuna.api.rest.story.dto.PublicStoryResponse;
import co.com.canalavuuna.api.rest.story.dto.PublicStorySummaryResponse;
import co.com.canalavuuna.model.adaptation.AdaptationLocale;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.model.story.PublishedChapter;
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
import java.util.List;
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

    @GetMapping
    public ResponseEntity<ResponseBuilder> index() {
        return cached(ResponseBuilder.success(readStories.index().stream().map(PublicStorySummaryResponse::from)
                .toList(), MessagesEnum.STORIES_FETCHED));
    }

    @GetMapping("/{storySlug}")
    public ResponseEntity<ResponseBuilder> story(@PathVariable("storySlug") String storySlug) {
        if (!SLUG.matcher(storySlug).matches()) {
            throw new StoryNotFoundException();
        }
        return cached(ResponseBuilder.success(PublicStoryResponse.from(readStories.story(storySlug)),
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
        // El original tiene que estar publicado (si no, 404 como siempre); la adaptacion, ademas, publicada.
        PublishedChapter chapter = readStories.chapter(storySlug, bookSlug, chapterSlug);
        List<String> locales = readAdaptations.availableLocales(chapter.chapter());
        if (locale == null || locale.isBlank() || AdaptationLocale.SOURCE.equals(locale)) {
            return cached(ResponseBuilder.success(PublicChapterResponse.from(chapter, locales),
                    MessagesEnum.CHAPTER_FETCHED));
        }
        return cached(ResponseBuilder.success(PublicChapterResponse.adapted(chapter,
                readAdaptations.published(chapter.chapter(), locale), locales), MessagesEnum.CHAPTER_FETCHED));
    }

    private static ResponseEntity<ResponseBuilder> cached(ResponseEntity<ResponseBuilder> response) {
        return ResponseEntity.status(response.getStatusCode()).cacheControl(CACHE).body(response.getBody());
    }
}
