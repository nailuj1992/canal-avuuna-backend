package co.com.canalavuuna.usecase.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationSettings;
import co.com.canalavuuna.model.adaptation.ContentLocalization;
import co.com.canalavuuna.model.adaptation.GenerationStatus;
import co.com.canalavuuna.model.adaptation.MetadataAdaptation;
import co.com.canalavuuna.model.adaptation.MetadataKind;
import co.com.canalavuuna.model.adaptation.RevisionOrigin;
import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;
import co.com.canalavuuna.model.adaptation.exceptions.AiProviderException;
import co.com.canalavuuna.model.exception.CustomException;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.BookDraft;
import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.StoryDraft;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Titulos y descripciones de relatos y libros: la IA propone, el administrador publica, el español es la reserva. */
class MetadataAdaptationsTest {

    private final AdaptationFakes fakes = new AdaptationFakes();
    private final AdaptationFakes.FakeAi ai = new AdaptationFakes.FakeAi();
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);
    private final AtomicLong ids = new AtomicLong();

    private ManageMetadataAdaptationsUseCase titles;
    private ReadAdaptationsUseCase read;
    private Story story;
    private Book book;

    @BeforeEach
    void setUp() {
        story = fakes.storyRepository.save(Story.create(id(), new StoryDraft("Las cenizas de Argus", "argus",
                "Una saga"), 0, clock.instant()));
        book = fakes.bookRepository.save(Book.create(id(), story.getId(),
                new BookDraft(BookKind.BOOK, "Una hija de Argus", "hija", null), 0, clock.instant()));
        wire(30);
    }

    private void wire(int perDay) {
        AdaptationSettings settings = new AdaptationSettings(perDay, 200_000, 1_000, 3, Duration.ZERO, 4_000,
                new BigDecimal("2.00"), new BigDecimal("8.00"));
        titles = new ManageMetadataAdaptationsUseCase(fakes.storyRepository, fakes.bookRepository,
                fakes.metadataRepository, fakes.metadataGenerationRepository, fakes.generationRepository,
                fakes.glossaryRepository, fakes.styleGuideRepository, new AdaptationFakes.LinesCodec(), ai, settings,
                this::id, clock);
        read = new ReadAdaptationsUseCase(fakes.adaptationRepository, fakes.revisionRepository,
                fakes.metadataRepository);
    }

    private UUID id() {
        return new UUID(0, ids.incrementAndGet());
    }

    private static String code(Throwable e) {
        return ((CustomException) e).getErrors().getFirst().code();
    }

    private ContentLocalization english() {
        return read.localization("en", List.of(story.getId()), List.of(book.getId()), List.of());
    }

    @Test
    void aiProposalIsNotPublicUntilTheAdminPublishesIt() {
        MetadataAdaptation proposed = titles.generate(MetadataKind.STORY, story.getId(), "en");

        assertThat(proposed.getProposed().title()).isEqualTo("EN Las cenizas de Argus");
        assertThat(proposed.getProposed().description()).isEqualTo("EN Una saga");
        assertThat(proposed.getProposedOrigin()).isEqualTo(RevisionOrigin.AI);
        assertThat(english().story(story).title()).isEqualTo("Las cenizas de Argus");
        assertThat(english().story(story).locale()).isEqualTo("es");

        MetadataAdaptation published = titles.publish(MetadataKind.STORY, story.getId(), "en",
                proposed.getLockVersion());

        assertThat(published.hasProposal()).isFalse();
        assertThat(english().story(story).title()).isEqualTo("EN Las cenizas de Argus");
        assertThat(english().story(story).locale()).isEqualTo("en");
        // El original no cambia
        assertThat(fakes.stories.get(story.getId()).getTitle()).isEqualTo("Las cenizas de Argus");
    }

    @Test
    void eachGenerationRecordsModelTokensAndCost() {
        titles.generate(MetadataKind.BOOK, book.getId(), "en");

        var generation = fakes.metadataGenerations.getFirst();
        assertThat(generation.status()).isEqualTo(GenerationStatus.SUCCEEDED);
        assertThat(generation.model()).isEqualTo("gpt-test-2026-01-01");
        assertThat(generation.inputTokens()).isEqualTo(1000);
        assertThat(generation.outputTokens()).isEqualTo(400);
        assertThat(generation.estimatedCost()).isEqualByComparingTo("0.0052");
        assertThat(generation.promptVersion()).isEqualTo(ManageMetadataAdaptationsUseCase.PROMPT_VERSION);
        // El libro no tiene descripcion: la traduccion tampoco; el relato va como contexto
        assertThat(fakes.metadata.values().iterator().next().getProposed().description()).isNull();
        assertThat(ai.prompts.getFirst().user()).contains("story=Las cenizas de Argus");
    }

    @Test
    void failedGenerationIsRecordedAndLeavesNothingProposed() {
        ai.failures.add(new AiProviderException("OpenAI answered 401", false));

        assertThatThrownBy(() -> titles.generate(MetadataKind.STORY, story.getId(), "en"))
                .isInstanceOf(AiProviderException.class);

        assertThat(fakes.metadataGenerations.getFirst().status()).isEqualTo(GenerationStatus.FAILED);
        assertThat(fakes.metadataGenerations.getFirst().errorMessage()).contains("401");
        assertThat(fakes.metadata.values().iterator().next().hasProposal()).isFalse();
    }

    @Test
    void invalidAnswersAreRetriedThenReported() {
        ai.answers.add(user -> "nothing useful");
        ai.answers.add(user -> "title=");

        MetadataAdaptation proposed = titles.generate(MetadataKind.STORY, story.getId(), "en");

        assertThat(proposed.getProposed().title()).isEqualTo("EN Las cenizas de Argus");
        assertThat(fakes.metadataGenerations.getFirst().attempts()).isEqualTo(3);
    }

    @Test
    void dailyLimitIsSharedWithChapterGenerations() {
        wire(1);
        titles.generate(MetadataKind.STORY, story.getId(), "en");

        assertThatThrownBy(() -> titles.generate(MetadataKind.BOOK, book.getId(), "en"))
                .isInstanceOf(AdaptationException.class)
                .satisfies(e -> assertThat(code(e)).isEqualTo("ADP-0429"));
        assertThat(ai.prompts).hasSize(1);
    }

    @Test
    void manualProposalAndConcurrentEditsAreProtected() {
        MetadataAdaptation saved = titles.saveProposal(MetadataKind.STORY, story.getId(), "en", "The Ashes of Argus",
                "A saga", 0);
        assertThat(saved.getProposedOrigin()).isEqualTo(RevisionOrigin.MANUAL);

        assertThatThrownBy(() -> titles.saveProposal(MetadataKind.STORY, story.getId(), "en", "Other", null, 0))
                .isInstanceOf(AdaptationException.class).satisfies(e -> assertThat(code(e)).isEqualTo("ADP-0409"));
        assertThatThrownBy(() -> titles.saveProposal(MetadataKind.STORY, story.getId(), "en", " ", null,
                saved.getLockVersion())).isInstanceOf(AdaptationException.class)
                .satisfies(e -> assertThat(code(e)).isEqualTo("ADP-0400"));
        assertThatThrownBy(() -> titles.publish(MetadataKind.BOOK, book.getId(), "en", 0))
                .isInstanceOf(AdaptationException.class).satisfies(e -> assertThat(code(e)).isEqualTo("ADP-0404"));
        assertThatThrownBy(() -> titles.saveProposal(MetadataKind.STORY, story.getId(), "fr", "x", null, 0))
                .isInstanceOf(AdaptationException.class).satisfies(e -> assertThat(code(e)).isEqualTo("ADP-0401"));
    }

    @Test
    void publishedTranslationIsMarkedOutdatedWhenTheSpanishChanges() {
        MetadataAdaptation saved = titles.saveProposal(MetadataKind.STORY, story.getId(), "en", "The Ashes", "A saga",
                0);
        titles.publish(MetadataKind.STORY, story.getId(), "en", saved.getLockVersion());
        fakes.stories.get(story.getId()).update(new StoryDraft("Las cenizas", "argus", "Una saga"), clock.instant());

        var item = titles.overview(story.getId(), "en").getFirst();

        assertThat(item.adaptation().isPublishedOutdated(item.source())).isTrue();
        // Lo publicado se sigue mostrando hasta que se revise
        assertThat(english().story(fakes.stories.get(story.getId())).title()).isEqualTo("The Ashes");
    }

    @Test
    void unpublishingFallsBackToSpanish() {
        MetadataAdaptation saved = titles.saveProposal(MetadataKind.BOOK, book.getId(), "en", "A Daughter", null, 0);
        MetadataAdaptation published = titles.publish(MetadataKind.BOOK, book.getId(), "en", saved.getLockVersion());
        assertThat(english().book(book).title()).isEqualTo("A Daughter");

        titles.unpublish(MetadataKind.BOOK, book.getId(), "en", published.getLockVersion());

        assertThat(english().book(book).title()).isEqualTo("Una hija de Argus");
        assertThat(english().book(book).locale()).isEqualTo("es");
    }

    @Test
    void unsupportedOrSourceLocaleShowsTheOriginal() {
        MetadataAdaptation saved = titles.saveProposal(MetadataKind.STORY, story.getId(), "en", "The Ashes", "A saga",
                0);
        titles.publish(MetadataKind.STORY, story.getId(), "en", saved.getLockVersion());

        for (String locale : new String[] {null, "", "es", "fr"}) {
            ContentLocalization localization = read.localization(locale, List.of(story.getId()), List.of(),
                    List.of());
            assertThat(localization.story(story).title()).isEqualTo("Las cenizas de Argus");
            assertThat(localization.locale()).isEqualTo("es");
        }
        assertThat(ReadAdaptationsUseCase.requestedTarget(" EN ")).contains("en");
    }

    @Test
    void untranslatedDescriptionFallsBackFieldByField() {
        Book described = fakes.bookRepository.save(Book.create(id(), story.getId(),
                new BookDraft(BookKind.EPILOGUE, "Epílogo", "epilogo", null), 1, clock.instant()));
        MetadataAdaptation saved = titles.saveProposal(MetadataKind.BOOK, described.getId(), "en", "Epilogue",
                "ignored: the original has no description", 0);
        assertThat(saved.getProposed().description()).isNull();
        titles.publish(MetadataKind.BOOK, described.getId(), "en", saved.getLockVersion());
        described.update(new BookDraft(BookKind.EPILOGUE, "Epílogo", "epilogo", "Nueva descripción"),
                clock.instant());

        var text = read.localization("en", List.of(), List.of(described.getId()), List.of()).book(described);

        assertThat(text.title()).isEqualTo("Epilogue");
        assertThat(text.description()).isEqualTo("Nueva descripción");
    }
}
