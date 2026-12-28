package co.com.canalavuuna.usecase.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationCostReport;
import co.com.canalavuuna.model.adaptation.AdaptationGeneration;
import co.com.canalavuuna.model.adaptation.AdaptationOverview;
import co.com.canalavuuna.model.adaptation.AdaptationRevision;
import co.com.canalavuuna.model.adaptation.AdaptationSettings;
import co.com.canalavuuna.model.adaptation.AdaptationStatus;
import co.com.canalavuuna.model.adaptation.GenerationStatus;
import co.com.canalavuuna.model.adaptation.GlossaryTreatment;
import co.com.canalavuuna.model.adaptation.RevisionOrigin;
import co.com.canalavuuna.model.adaptation.RevisionStatus;
import co.com.canalavuuna.model.adaptation.StyleGuide;
import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;
import co.com.canalavuuna.model.adaptation.exceptions.AiProviderException;
import co.com.canalavuuna.model.exception.CustomException;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.BookDraft;
import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.ChapterDraft;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.StoryDraft;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Flujo de adaptaciones con repositorios en memoria y un proveedor de IA simulado (sin llamadas reales). */
class AdaptationUseCasesTest {

    private static final String SPANISH = "Hola mundo\n---\nLa Legión Ardiente llegó a Argus\nFin";

    private final AdaptationFakes fakes = new AdaptationFakes();
    private final AdaptationFakes.FakeAi ai = new AdaptationFakes.FakeAi();
    private final AdaptationFakes.LinesCodec codec = new AdaptationFakes.LinesCodec();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-01T10:00:00Z"));
    private final AtomicLong ids = new AtomicLong();
    /** Trabajador "manual": las tareas se ejecutan cuando la prueba quiere (para simular concurrencia). */
    private final List<Runnable> queued = new ArrayList<>();

    private AdaptationSettings settings = settings(30);
    private GenerateAdaptationUseCase generate;
    private RequestAdaptationUseCase request;
    private ManageAdaptationsUseCase manage;
    private ReadAdaptationsUseCase read;
    private Chapter chapter;
    private Story story;

    @BeforeEach
    void setUp() {
        story = fakes.storyRepository.save(Story.create(id(), new StoryDraft("Avuuna", "avuuna", null), 0,
                clock.instant()));
        Book book = fakes.bookRepository.save(Book.create(id(), story.getId(),
                new BookDraft(BookKind.BOOK, "Libro uno", "libro-uno", null), 0, clock.instant()));
        chapter = fakes.chapterRepository.save(Chapter.create(id(), book.getId(),
                new ChapterDraft("El viaje", "el-viaje", SPANISH, 9), 0, clock.instant()));
        wire();
    }

    private void wire() {
        generate = new GenerateAdaptationUseCase(fakes.adaptationRepository, fakes.revisionRepository,
                fakes.generationRepository, fakes.chapterRepository, fakes.bookRepository, fakes.storyRepository,
                fakes.glossaryRepository, fakes.styleGuideRepository, codec, ai, queued::add, settings,
                this::id, clock);
        request = new RequestAdaptationUseCase(fakes.adaptationRepository, fakes.generationRepository,
                fakes.chapterRepository, codec, ai, generate, settings, this::id, clock);
        manage = new ManageAdaptationsUseCase(fakes.adaptationRepository, fakes.revisionRepository,
                fakes.generationRepository, fakes.chapterRepository, this::id, clock);
        read = new ReadAdaptationsUseCase(fakes.adaptationRepository, fakes.revisionRepository,
                fakes.metadataRepository);
    }

    private static AdaptationSettings settings(int perDay) {
        return new AdaptationSettings(perDay, 200_000, 1_000, 3, Duration.ZERO, 4_000,
                new BigDecimal("2.00"), new BigDecimal("8.00"));
    }

    private UUID id() {
        return new UUID(0, ids.incrementAndGet());
    }

    private void runWorker() {
        while (!queued.isEmpty()) {
            queued.removeFirst().run();
        }
    }

    private AdaptationGeneration generateNow() {
        AdaptationGeneration g = request.request(chapter.getId(), "en", true);
        runWorker();
        return fakes.generationRepository.findById(g.getId()).orElseThrow();
    }

    private void editSpanish(String content, int words) {
        clock.advance(Duration.ofMinutes(1));
        Chapter stored = fakes.chapters.get(chapter.getId());
        stored.edit(new ChapterDraft(stored.getTitle(), stored.getSlug(), content, words), stored.getVersion(),
                clock.instant());
        fakes.chapterRepository.saveText(stored, stored.getVersion() - 1);
        chapter = stored;
    }

    private AdaptationOverview approve(AdaptationRevision revision) {
        AdaptationOverview overview = manage.overview(revision.getAdaptationId());
        return manage.approve(revision.getId(), revision.getEditVersion(),
                overview.adaptation().getLockVersion());
    }

    private static String code(Throwable e) {
        return ((CustomException) e).getErrors().getFirst().code();
    }

    // ------------------------------------------------------------------ generacion

    @Test
    void generationCreatesAProposalWithModelTokensAndCostAndNeverTouchesTheSpanish() {
        AdaptationGeneration done = generateNow();

        assertThat(done.getStatus()).isEqualTo(GenerationStatus.SUCCEEDED);
        assertThat(done.getModel()).isEqualTo("gpt-test-2026-01-01");
        assertThat(done.getInputTokens()).isEqualTo(1000);
        assertThat(done.getOutputTokens()).isEqualTo(400);
        // 1000 * 2 / 1e6 + 400 * 8 / 1e6
        assertThat(done.getEstimatedCost()).isEqualByComparingTo("0.0052");
        assertThat(done.getSourceWords()).isEqualTo(9);
        assertThat(done.getSegmentsTotal()).isEqualTo(3);

        AdaptationRevision proposal = fakes.revisionRepository.findById(done.getRevisionId()).orElseThrow();
        assertThat(proposal.getStatus()).isEqualTo(RevisionStatus.PROPOSED);
        assertThat(proposal.getOrigin()).isEqualTo(RevisionOrigin.AI);
        assertThat(proposal.getSourceVersion()).isEqualTo(chapter.getVersion());
        assertThat(proposal.getTitle()).isEqualTo("EN El viaje");
        assertThat(proposal.getContent()).isEqualTo("EN Hola mundo\nEN La Legión Ardiente llegó a Argus\nEN Fin");
        assertThat(fakes.chapters.get(chapter.getId()).getContent()).isEqualTo(SPANISH);

        AdaptationOverview overview = manage.overview(proposal.getAdaptationId());
        assertThat(overview.status()).isEqualTo(AdaptationStatus.PENDING_REVIEW);
        assertThat(overview.current()).isNull();
    }

    @Test
    void promptCarriesRulesStyleGuideAndOnlyTheGlossaryTermsThatAppear() {
        ManageGlossaryUseCase glossary = new ManageGlossaryUseCase(fakes.glossaryRepository, this::id, clock);
        glossary.create("en", "Legión Ardiente", "Burning Legion", GlossaryTreatment.OFFICIAL, null, true);
        glossary.create("en", "Naaru", "Naaru", GlossaryTreatment.KEEP, null, true);
        new ManageStyleGuideUseCase(fakes.styleGuideRepository, clock).save(new StyleGuide("en",
                "Close third person", "Epic", null, null, null, null, null, null, null, 0, null));

        generateNow();

        String system = ai.prompts.getFirst().system();
        assertThat(system).contains("Burning Legion").doesNotContain("Naaru").contains("Close third person");
        assertThat(system.toLowerCase()).contains("dialog");
    }

    @Test
    void transientProviderErrorsAreRetriedAndCounted() {
        ai.failures.add(AdaptationFakes.FakeAi.transientError());

        AdaptationGeneration done = generateNow();

        assertThat(done.getStatus()).isEqualTo(GenerationStatus.SUCCEEDED);
        assertThat(done.getAttempts()).isEqualTo(2);
        assertThat(ai.prompts).hasSize(2);
    }

    @Test
    void anAnswerThatBreaksTheFormatIsRetriedAndItsTokensStillCount() {
        ai.answers.add(user -> "u1=<bad>roto\n");

        AdaptationGeneration done = generateNow();

        assertThat(done.getStatus()).isEqualTo(GenerationStatus.SUCCEEDED);
        assertThat(done.getInputTokens()).isEqualTo(2000);
        assertThat(done.getOutputTokens()).isEqualTo(800);
    }

    @Test
    void aUnitTheAiLeavesOutIsAskedForAloneAndTheRestIsKept() {
        // La IA omite u2 en la primera respuesta (lo que fallaba con "missing unit")
        ai.answers.add(user -> AdaptationFakes.FakeAi.translate(user).replaceAll("(?m)^u2=.*\n", ""));

        AdaptationGeneration done = generateNow();

        assertThat(done.getStatus()).isEqualTo(GenerationStatus.SUCCEEDED);
        assertThat(done.getAttempts()).isEqualTo(2);
        String retry = ai.prompts.get(1).user();
        assertThat(retry).contains("u2=La Legión Ardiente llegó a Argus").doesNotContain("u1=").doesNotContain("u3=")
                .doesNotContain("title=");
        AdaptationRevision proposal = fakes.revisionRepository.findById(done.getRevisionId()).orElseThrow();
        assertThat(proposal.getTitle()).isEqualTo("EN El viaje");
        assertThat(proposal.getContent()).isEqualTo("EN Hola mundo\nEN La Legión Ardiente llegó a Argus\nEN Fin");
    }

    @Test
    void aUnitThatKeepsFailingFailsTheGenerationNamingIt() {
        for (int i = 0; i < 3; i++) {
            ai.answers.add(user -> AdaptationFakes.FakeAi.translate(user).replaceAll("(?m)^u2=.*\n", ""));
        }

        AdaptationGeneration done = generateNow();

        assertThat(done.getStatus()).isEqualTo(GenerationStatus.FAILED);
        assertThat(done.getErrorMessage()).contains("missing unit u2");
        assertThat(ai.prompts).hasSize(3);
        assertThat(fakes.revisions).isEmpty();
    }

    @Test
    void unitsWithoutLettersAreKeptAsTheyAreWithoutTheAi() {
        editSpanish("Hola mundo\n***\n…\nFin", 2);

        AdaptationGeneration done = generateNow();

        assertThat(done.getStatus()).isEqualTo(GenerationStatus.SUCCEEDED);
        assertThat(ai.prompts.getFirst().user()).doesNotContain("***").doesNotContain("…");
        assertThat(fakes.revisionRepository.findById(done.getRevisionId()).orElseThrow().getContent())
                .isEqualTo("EN Hola mundo\n***\n…\nEN Fin");
    }

    @Test
    void aPermanentProviderErrorFailsTheGenerationWithoutProposal() {
        ai.failures.add(new AiProviderException("OpenAI rejected the API key (401)", false));

        AdaptationGeneration done = generateNow();

        assertThat(done.getStatus()).isEqualTo(GenerationStatus.FAILED);
        assertThat(done.getErrorMessage()).contains("401");
        assertThat(done.getRevisionId()).isNull();
        assertThat(fakes.revisions).isEmpty();
        assertThat(ai.prompts).hasSize(1);
        assertThat(manage.overview(done.getAdaptationId()).status()).isEqualTo(AdaptationStatus.FAILED);
    }

    @Test
    void exhaustedRetriesFailTheGeneration() {
        for (int i = 0; i < 3; i++) {
            ai.failures.add(AdaptationFakes.FakeAi.transientError());
        }
        AdaptationGeneration done = generateNow();

        assertThat(done.getStatus()).isEqualTo(GenerationStatus.FAILED);
        assertThat(ai.prompts).hasSize(3);
    }

    @Test
    void aSecondRequestWhileOneIsActiveReturnsTheSameGeneration() {
        AdaptationGeneration first = request.request(chapter.getId(), "en", true);
        AdaptationGeneration second = request.request(chapter.getId(), "en", true);

        assertThat(second.getId()).isEqualTo(first.getId());
        assertThat(queued).hasSize(1);
        runWorker();
        assertThat(ai.prompts).hasSize(1);
    }

    @Test
    void aGenerationRunsOnlyOnceEvenIfSubmittedTwice() {
        AdaptationGeneration g = request.request(chapter.getId(), "en", true);
        generate.submit(g.getId());
        runWorker();

        assertThat(ai.prompts).hasSize(1);
        assertThat(fakes.revisions).hasSize(1);
    }

    @Test
    void theDailyLimitStopsNewGenerations() {
        settings = settings(1);
        wire();
        generateNow();

        assertThatThrownBy(() -> request.request(chapter.getId(), "en", true))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ADP-0429"));
        clock.advance(Duration.ofHours(25));
        assertThat(request.request(chapter.getId(), "en", true).getStatus()).isEqualTo(GenerationStatus.QUEUED);
    }

    @Test
    void historyListsChapterAndTitleGenerationsWithTotalsAndFilters() {
        generateNow();
        clock.advance(Duration.ofMinutes(5));
        ai.failures.add(new AiProviderException("OpenAI answered 401", false));
        generateNow();
        clock.advance(Duration.ofMinutes(5));
        ManageMetadataAdaptationsUseCase titles = new ManageMetadataAdaptationsUseCase(fakes.storyRepository,
                fakes.bookRepository, fakes.metadataRepository, fakes.metadataGenerationRepository,
                fakes.generationRepository, fakes.glossaryRepository, fakes.styleGuideRepository, codec, ai, settings,
                this::id, clock);
        titles.generate(co.com.canalavuuna.model.adaptation.MetadataKind.STORY, story.getId(), "en");
        ReadAiHistoryUseCase history = new ReadAiHistoryUseCase(fakes.generationRepository,
                fakes.metadataGenerationRepository, fakes.adaptationRepository, fakes.metadataRepository,
                fakes.storyRepository, fakes.bookRepository, fakes.chapterRepository, clock);
        clock.advance(Duration.ofMinutes(1));

        var all = history.history(null, null, null, null);

        assertThat(all.generations()).isEqualTo(3);
        assertThat(all.succeeded()).isEqualTo(2);
        assertThat(all.failed()).isEqualTo(1);
        assertThat(all.entries()).extracting(e -> e.kind()).containsExactly("STORY", "CHAPTER", "CHAPTER");
        assertThat(all.entries().getFirst().title()).isEqualTo("Avuuna");
        assertThat(all.entries().get(1).errorMessage()).contains("401");
        assertThat(all.entries().get(2).title()).isEqualTo("El viaje");
        assertThat(all.entries().get(2).storyTitle()).isEqualTo("Avuuna");
        assertThat(all.entries().get(2).storyId()).isEqualTo(story.getId());
        assertThat(all.inputTokens()).isEqualTo(all.entries().stream().mapToLong(e -> e.inputTokens()).sum());
        assertThat(all.estimatedCost()).isPositive();
        assertThat(all.models()).contains("gpt-test-2026-01-01");

        assertThat(history.history(null, null, GenerationStatus.FAILED, null).entries()).hasSize(1);
        assertThat(history.history(null, null, null, "other-model").generations()).isZero();
        // Fuera del periodo
        assertThat(history.history(clock.instant().minus(Duration.ofDays(2)), clock.instant().minus(Duration.ofDays(1)),
                null, null).generations()).isZero();
        assertThatThrownBy(() -> history.history(clock.instant(), clock.instant().minus(Duration.ofDays(1)), null,
                null)).satisfies(e -> assertThat(code(e)).isEqualTo("ADP-0400"));
        assertThatThrownBy(() -> history.history(clock.instant().minus(Duration.ofDays(400)), clock.instant(), null,
                null)).satisfies(e -> assertThat(code(e)).isEqualTo("ADP-0400"));
    }

    @Test
    void requestsAreRejectedWithoutProviderOrForUnsupportedLanguages() {
        assertThatThrownBy(() -> request.request(chapter.getId(), "fr", true))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ADP-0401"));
        assertThatThrownBy(() -> request.request(chapter.getId(), "es", true))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ADP-0401"));
        ai.configured = false;
        assertThatThrownBy(() -> request.request(chapter.getId(), "en", true))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ADP-0503"));
        assertThat(request.info().configured()).isFalse();
    }

    @Test
    void anInterruptedGenerationIsFailedAndAQueuedOneResumesOnRecovery() {
        AdaptationGeneration g = request.request(chapter.getId(), "en", true);
        queued.clear(); // el servidor "se reinicia" antes de ejecutarla

        generate.recover();
        runWorker();

        assertThat(fakes.generationRepository.findById(g.getId()).orElseThrow().getStatus())
                .isEqualTo(GenerationStatus.SUCCEEDED);

        AdaptationGeneration running = fakes.generations.values().iterator().next().toBuilder()
                .id(id()).status(GenerationStatus.RUNNING).revisionId(null).build();
        fakes.generations.put(running.getId(), running);
        generate.recover();
        assertThat(fakes.generations.get(running.getId()).getStatus()).isEqualTo(GenerationStatus.FAILED);
    }

    // ------------------------------------------------------------------ versiones del original

    @Test
    void whenTheSpanishChangesTheApprovedEnglishStaysAndBecomesOutdated() {
        AdaptationRevision first = proposal(generateNow());
        approve(first);
        AdaptationOverview overview = manage.overview(first.getAdaptationId());
        assertThat(overview.status()).isEqualTo(AdaptationStatus.APPROVED);
        manage.publish(first.getAdaptationId(), overview.adaptation().getLockVersion());

        editSpanish("Hola mundo\n---\nLa Legión Ardiente cayó sobre Argus\nFin", 9);

        overview = manage.overview(first.getAdaptationId());
        assertThat(overview.status()).isEqualTo(AdaptationStatus.OUTDATED);
        assertThat(overview.outdated()).isTrue();
        assertThat(overview.current().getContent()).isEqualTo(first.getContent());
        assertThat(read.published(chapter, "en").content()).isEqualTo(first.getContent());
        assertThat(read.published(chapter, "en").outdated()).isTrue();
    }

    @Test
    void regeneratingReusesTheUnchangedParagraphsAndOnlySendsWhatChanged() {
        AdaptationRevision first = proposal(generateNow());
        approve(first);
        editSpanish("Hola mundo\n---\nLa Legión Ardiente cayó sobre Argus\nFin", 9);
        ai.prompts.clear();

        AdaptationGeneration second = generateNow();

        assertThat(second.getSegmentsReused()).isEqualTo(2);
        assertThat(ai.prompts).hasSize(1);
        assertThat(ai.prompts.getFirst().user()).contains("cayó").doesNotContain("Hola mundo=")
                .doesNotContain("title=");
        AdaptationRevision proposal = proposal(second);
        assertThat(proposal.getContent()).isEqualTo("EN Hola mundo\nEN La Legión Ardiente cayó sobre Argus\nEN Fin");
        assertThat(proposal.getTitle()).isEqualTo(first.getTitle());
        assertThat(proposal.getBaseRevisionId()).isEqualTo(first.getId());
        // La vigente no cambia hasta aprobar
        assertThat(manage.overview(first.getAdaptationId()).current().getId()).isEqualTo(first.getId());
    }

    @Test
    void aGenerationUsesTheSpanishAtTheMomentItRunsNotWhenItWasRequested() {
        AdaptationGeneration g = request.request(chapter.getId(), "en", true);
        int requestedAt = g.getSourceVersion();
        editSpanish("Uno\nDos", 2);
        runWorker();

        AdaptationGeneration done = fakes.generationRepository.findById(g.getId()).orElseThrow();
        assertThat(done.getSourceVersion()).isGreaterThan(requestedAt).isEqualTo(chapter.getVersion());
        assertThat(proposal(done).getContent()).isEqualTo("EN Uno\nEN Dos");
    }

    @Test
    void aProposalBasedOnAnOlderOriginalCannotReplaceANewerApprovedVersion() {
        AdaptationRevision old = proposal(generateNow());
        AdaptationRevision manualOld = manage.createDraft(old.getAdaptationId(), old.getId());
        editSpanish("Uno\nDos", 2);
        AdaptationRevision fresh = proposal(generateNow());

        approve(fresh);

        // Las propuestas sobre el original anterior quedaron reemplazadas al aprobar la nueva
        assertThat(fakes.revisions.get(old.getId()).getStatus()).isEqualTo(RevisionStatus.SUPERSEDED);
        assertThat(fakes.revisions.get(manualOld.getId()).getStatus()).isEqualTo(RevisionStatus.SUPERSEDED);

        // Y aunque una siguiera propuesta, no podria sustituir a la vigente
        AdaptationRevision late = fakes.revisions.get(old.getId()).toBuilder().status(RevisionStatus.PROPOSED).build();
        fakes.revisions.put(late.getId(), late);
        assertThatThrownBy(() -> approve(late)).satisfies(e -> assertThat(code(e)).isEqualTo("ADP-0411"));
        assertThat(manage.overview(fresh.getAdaptationId()).current().getId()).isEqualTo(fresh.getId());
    }

    // ------------------------------------------------------------------ revision editorial

    @Test
    void editorialEditsAreKeptAsDraftsAndConflictsAreDetected() {
        AdaptationRevision proposal = proposal(generateNow());

        AdaptationRevision edited = manage.edit(proposal.getId(), proposal.getEditVersion(), "The journey",
                "Hello world\nEN La Legión Ardiente llegó a Argus\nThe end", 9);
        assertThat(edited.getEditVersion()).isEqualTo(proposal.getEditVersion() + 1);
        assertThat(edited.getTitle()).isEqualTo("The journey");

        // Otra pestaña con la version anterior no pisa la edicion
        assertThatThrownBy(() -> manage.edit(proposal.getId(), proposal.getEditVersion(), "x", "y", 1))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ADP-0409"));
        assertThatThrownBy(() -> manage.approve(proposal.getId(), proposal.getEditVersion(), 0))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ADP-0409"));

        approve(edited);
        // Aprobada, ya no se edita: los cambios van en un borrador nuevo que parte de ella
        AdaptationRevision approved = fakes.revisionRepository.findById(edited.getId()).orElseThrow();
        assertThatThrownBy(() -> manage.edit(approved.getId(), approved.getEditVersion(), "x", "y", 1))
                .isInstanceOf(AdaptationException.class);
        AdaptationRevision draft = manage.createDraft(approved.getAdaptationId(), null);
        assertThat(draft.getOrigin()).isEqualTo(RevisionOrigin.MANUAL);
        assertThat(draft.getContent()).isEqualTo(approved.getContent());
        assertThat(draft.getBaseRevisionId()).isEqualTo(approved.getId());
        assertThat(draft.getNumber()).isEqualTo(2);
    }

    @Test
    void aNewGenerationDoesNotTouchAProposalBeingEdited() {
        AdaptationRevision first = proposal(generateNow());
        AdaptationRevision edited = manage.edit(first.getId(), first.getEditVersion(), "Mine", "Mine\nMine\nMine", 3);

        AdaptationRevision second = proposal(generateNow());

        assertThat(second.getId()).isNotEqualTo(first.getId());
        AdaptationRevision kept = fakes.revisionRepository.findById(first.getId()).orElseThrow();
        assertThat(kept.getContent()).isEqualTo("Mine\nMine\nMine");
        assertThat(kept.getEditVersion()).isEqualTo(edited.getEditVersion());
        assertThat(manage.history(first.getAdaptationId())).hasSize(2);
    }

    @Test
    void discardedProposalsStayInTheHistory() {
        AdaptationRevision proposal = proposal(generateNow());
        AdaptationRevision discarded = manage.discard(proposal.getId(), proposal.getEditVersion());

        assertThat(discarded.getStatus()).isEqualTo(RevisionStatus.DISCARDED);
        assertThat(manage.history(proposal.getAdaptationId())).extracting(AdaptationRevision::getId)
                .containsExactly(proposal.getId());
        assertThat(manage.overview(proposal.getAdaptationId()).status()).isEqualTo(AdaptationStatus.DRAFT);
        assertThatThrownBy(() -> approve(fakes.revisionRepository.findById(proposal.getId()).orElseThrow()))
                .isInstanceOf(AdaptationException.class);
    }

    // ------------------------------------------------------------------ publicacion

    @Test
    void approvingDoesNotPublishAndPublishingRequiresAnApprovedVersion() {
        AdaptationRevision proposal = proposal(generateNow());
        UUID adaptationId = proposal.getAdaptationId();

        assertThatThrownBy(() -> manage.publish(adaptationId, 0)).satisfies(e -> assertThat(code(e))
                .isEqualTo("ADP-0410"));
        assertThatThrownBy(() -> read.published(chapter, "en"))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ADP-0405"));

        AdaptationOverview approved = approve(proposal);
        assertThat(read.availableLocales(chapter)).containsExactly("es");

        AdaptationOverview published = manage.publish(adaptationId, approved.adaptation().getLockVersion());
        assertThat(published.status()).isEqualTo(AdaptationStatus.PUBLISHED);
        assertThat(read.availableLocales(chapter)).containsExactly("es", "en");
        assertThat(read.published(chapter, "en").content()).startsWith("EN Hola mundo");

        // Un lock viejo no despublica
        assertThatThrownBy(() -> manage.unpublish(adaptationId, approved.adaptation().getLockVersion()))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ADP-0409"));
        manage.unpublish(adaptationId, published.adaptation().getLockVersion());
        assertThat(read.availableLocales(chapter)).containsExactly("es");
    }

    @Test
    void approvingANewVersionDoesNotChangeWhatIsPublishedUntilPublishedAgain() {
        AdaptationRevision first = proposal(generateNow());
        AdaptationOverview o = approve(first);
        o = manage.publish(first.getAdaptationId(), o.adaptation().getLockVersion());
        editSpanish("Uno\nDos", 2);
        AdaptationRevision second = proposal(generateNow());

        o = approve(second);

        assertThat(read.published(chapter, "en").content()).isEqualTo(first.getContent());
        assertThat(o.current().getId()).isEqualTo(second.getId());
        manage.publish(first.getAdaptationId(), o.adaptation().getLockVersion());
        assertThat(read.published(chapter, "en").content()).isEqualTo(second.getContent());
        assertThat(read.published(chapter, "en").outdated()).isFalse();
    }

    // ------------------------------------------------------------------ costes

    @Test
    void theCostReportAddsUpTokensAndProjectsTheRestOfTheWork() {
        Book book = fakes.books.values().iterator().next();
        fakes.chapterRepository.save(Chapter.create(id(), book.getId(),
                new ChapterDraft("Pendiente", "pendiente", "uno dos tres", 900), 1, clock.instant()));
        approve(proposal(generateNow()));

        ReportAdaptationCostsUseCase costs = new ReportAdaptationCostsUseCase(fakes.storyRepository,
                fakes.bookRepository, fakes.chapterRepository, fakes.adaptationRepository,
                fakes.generationRepository, settings);
        AdaptationCostReport report = costs.report(story.getId(), "en");

        assertThat(report.chapters()).hasSize(2);
        assertThat(report.totalGenerations()).isEqualTo(1);
        assertThat(report.inputTokens()).isEqualTo(1000);
        assertThat(report.outputTokens()).isEqualTo(400);
        assertThat(report.totalCost()).isEqualByComparingTo("0.0052");
        assertThat(report.models()).containsExactly("gpt-test-2026-01-01");
        assertThat(report.pendingWords()).isEqualTo(900);
        // 0.0052 por 9 palabras -> 900 palabras = 0.52
        assertThat(report.projectedCost()).isEqualByComparingTo("0.52");
        assertThat(report.pricesConfigured()).isTrue();
        assertThat(report.chapters().getFirst().adapted()).isTrue();
        assertThat(report.chapters().getFirst().lastModel()).isEqualTo("gpt-test-2026-01-01");
    }

    @Test
    void aManualDraftCanBeStartedWithoutAiAndWithoutTouchingTheSpanish() {
        ai.configured = false;

        AdaptationRevision draft = manage.createDraftForChapter(chapter.getId(), "en");
        AdaptationRevision again = manage.createDraftForChapter(chapter.getId(), "en");

        assertThat(draft.getOrigin()).isEqualTo(RevisionOrigin.MANUAL);
        assertThat(draft.getContent()).isEqualTo(SPANISH);
        assertThat(again.getAdaptationId()).isEqualTo(draft.getAdaptationId());
        assertThat(fakes.adaptations).hasSize(1);
        assertThat(ai.prompts).isEmpty();
        assertThatThrownBy(() -> manage.createDraftForChapter(chapter.getId(), "es"))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ADP-0401"));
    }

    private AdaptationRevision proposal(AdaptationGeneration generation) {
        assertThat(generation.getStatus()).isEqualTo(GenerationStatus.SUCCEEDED);
        return fakes.revisionRepository.findById(generation.getRevisionId()).orElseThrow();
    }

    /** Reloj que se adelanta a mano. */
    static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
