package co.com.canalavuuna.usecase.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationBatch;
import co.com.canalavuuna.model.adaptation.AdaptationGeneration;
import co.com.canalavuuna.model.adaptation.AdaptationReply;
import co.com.canalavuuna.model.adaptation.AdaptationRevision;
import co.com.canalavuuna.model.adaptation.AdaptationUnit;
import co.com.canalavuuna.model.adaptation.AiCompletion;
import co.com.canalavuuna.model.adaptation.AiPrompt;
import co.com.canalavuuna.model.adaptation.ChapterAdaptation;
import co.com.canalavuuna.model.adaptation.GenerationStatus;
import co.com.canalavuuna.model.adaptation.GlossaryTerm;
import co.com.canalavuuna.model.adaptation.MetadataAdaptation;
import co.com.canalavuuna.model.adaptation.MetadataGeneration;
import co.com.canalavuuna.model.adaptation.MetadataKind;
import co.com.canalavuuna.model.adaptation.RebuiltDocument;
import co.com.canalavuuna.model.adaptation.RevisionStatus;
import co.com.canalavuuna.model.adaptation.SegmentedDocument;
import co.com.canalavuuna.model.adaptation.StyleGuide;
import co.com.canalavuuna.model.adaptation.exceptions.AiProviderException;
import co.com.canalavuuna.model.adaptation.exceptions.InvalidMarkupException;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationDocumentCodec;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationGenerationRepository;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationRevisionRepository;
import co.com.canalavuuna.model.adaptation.gateways.AiProvider;
import co.com.canalavuuna.model.adaptation.gateways.ChapterAdaptationRepository;
import co.com.canalavuuna.model.adaptation.gateways.GlossaryRepository;
import co.com.canalavuuna.model.adaptation.gateways.MetadataAdaptationRepository;
import co.com.canalavuuna.model.adaptation.gateways.MetadataGenerationRepository;
import co.com.canalavuuna.model.adaptation.gateways.StyleGuideRepository;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * Repositorios en memoria, un codec de texto sencillo y un proveedor de IA simulado (nunca se llama a OpenAI en las
 * pruebas). El codec de prueba trata el contenido como lineas: cada linea no vacia es un fragmento; "---" es un
 * separador de escena. El de verdad (Tiptap) se prueba en rich-text y de punta a punta en la integracion.
 */
final class AdaptationFakes {

    // ------------------------------------------------------------------ relatos
    final Map<UUID, Story> stories = new LinkedHashMap<>();
    final Map<UUID, Book> books = new LinkedHashMap<>();
    final Map<UUID, Chapter> chapters = new LinkedHashMap<>();

    final StoryRepository storyRepository = new StoryRepository() {
        public List<Story> findAllOrdered() { return List.copyOf(stories.values()); }
        public Optional<Story> findById(UUID id) { return Optional.ofNullable(stories.get(id)); }
        public Optional<Story> findBySlug(String slug) { return Optional.empty(); }
        public Story save(Story story) { stories.put(story.getId(), story); return story; }
        public void saveAll(List<Story> all) { all.forEach(this::save); }
        public void deleteById(UUID id) { stories.remove(id); }
    };

    final BookRepository bookRepository = new BookRepository() {
        public List<Book> findAll() { return List.copyOf(books.values()); }
        public List<Book> findByStory(UUID storyId) {
            return books.values().stream().filter(b -> b.getStoryId().equals(storyId)).toList();
        }
        public Optional<Book> findById(UUID id) { return Optional.ofNullable(books.get(id)); }
        public Optional<Book> findByStoryAndSlug(UUID storyId, String slug) { return Optional.empty(); }
        public Book save(Book book) { books.put(book.getId(), book); return book; }
        public void saveAll(List<Book> all) { all.forEach(this::save); }
        public void deleteById(UUID id) { books.remove(id); }
    };

    final ChapterRepository chapterRepository = new ChapterRepository() {
        public List<ChapterSummary> findAllSummaries() { return chapters.values().stream().map(AdaptationFakes::summary).toList(); }
        public List<ChapterSummary> findSummariesByBook(UUID bookId) {
            return chapters.values().stream().filter(c -> c.getBookId().equals(bookId))
                    .sorted(Comparator.comparingInt(Chapter::getPosition)).map(AdaptationFakes::summary).toList();
        }
        public List<Chapter> findAll() { return List.copyOf(chapters.values()); }
        public List<Chapter> findByBook(UUID bookId) {
            return chapters.values().stream().filter(c -> c.getBookId().equals(bookId)).toList();
        }
        public Optional<Chapter> findById(UUID id) { return Optional.ofNullable(chapters.get(id)); }
        public Optional<Chapter> findByBookAndSlug(UUID bookId, String slug) { return Optional.empty(); }
        public Chapter save(Chapter chapter) { chapters.put(chapter.getId(), chapter); return chapter; }
        public boolean saveText(Chapter chapter, int expectedVersion) { chapters.put(chapter.getId(), chapter); return true; }
        public boolean savePublication(Chapter chapter, Instant previousPublishAt) { return true; }
        public void savePositions(List<Chapter> all) {
            // las adaptaciones no dependen de la posicion
        }
        public void deleteById(UUID id) { chapters.remove(id); }
        public List<ChapterSummary> findUnannounced(Instant now, int limit) { return List.of(); }
        public void markAnnounced(UUID id, Instant announcedAt) {
            // los anuncios no intervienen en las adaptaciones
        }
    };

    static ChapterSummary summary(Chapter c) {
        return ChapterSummary.of(c);
    }

    // ------------------------------------------------------------------ adaptaciones
    final Map<UUID, ChapterAdaptation> adaptations = new LinkedHashMap<>();
    final Map<UUID, AdaptationRevision> revisions = new LinkedHashMap<>();
    final Map<UUID, AdaptationGeneration> generations = new LinkedHashMap<>();
    final Map<UUID, MetadataAdaptation> metadata = new LinkedHashMap<>();
    final List<MetadataGeneration> metadataGenerations = new ArrayList<>();
    final Map<UUID, GlossaryTerm> terms = new LinkedHashMap<>();
    final Map<String, StyleGuide> guides = new HashMap<>();

    final ChapterAdaptationRepository adaptationRepository = new ChapterAdaptationRepository() {
        public Optional<ChapterAdaptation> findById(UUID id) { return Optional.ofNullable(copy(adaptations.get(id))); }
        public List<ChapterAdaptation> findByIds(Collection<UUID> ids) {
            return ids.stream().filter(adaptations::containsKey).map(id -> copy(adaptations.get(id))).toList();
        }
        public Optional<ChapterAdaptation> findByChapterAndLocale(UUID chapterId, String locale) {
            return adaptations.values().stream().filter(a -> a.getChapterId().equals(chapterId)
                    && a.getTargetLocale().equals(locale)).findFirst().map(AdaptationFakes::copy);
        }
        public List<ChapterAdaptation> findByChapter(UUID chapterId) {
            return adaptations.values().stream().filter(a -> a.getChapterId().equals(chapterId))
                    .map(AdaptationFakes::copy).toList();
        }
        public List<ChapterAdaptation> findByChapters(Collection<UUID> ids, String locale) {
            return adaptations.values().stream().filter(a -> ids.contains(a.getChapterId())
                    && a.getTargetLocale().equals(locale)).map(AdaptationFakes::copy).toList();
        }
        public ChapterAdaptation createIfAbsent(ChapterAdaptation a) {
            return findByChapterAndLocale(a.getChapterId(), a.getTargetLocale()).orElseGet(() -> {
                adaptations.put(a.getId(), copy(a));
                return copy(a);
            });
        }
        public boolean approve(ChapterAdaptation a, int expectedLock, AdaptationRevision r, int expectedEdit) {
            ChapterAdaptation stored = adaptations.get(a.getId());
            AdaptationRevision rev = revisions.get(r.getId());
            if (stored.getLockVersion() != expectedLock || rev.getStatus() != RevisionStatus.PROPOSED
                    || rev.getEditVersion() != expectedEdit) {
                return false;
            }
            adaptations.put(a.getId(), copy(a));
            revisions.put(r.getId(), r.toBuilder().build());
            revisions.replaceAll((id, other) -> other.getAdaptationId().equals(a.getId())
                    && other.getStatus() == RevisionStatus.PROPOSED && !id.equals(r.getId())
                    && other.getSourceVersion() <= r.getSourceVersion()
                    ? other.toBuilder().status(RevisionStatus.SUPERSEDED).build() : other);
            return true;
        }
        public boolean savePublication(ChapterAdaptation a, int expectedLock) {
            if (adaptations.get(a.getId()).getLockVersion() != expectedLock) {
                return false;
            }
            adaptations.put(a.getId(), copy(a));
            return true;
        }
    };

    final AdaptationRevisionRepository revisionRepository = new AdaptationRevisionRepository() {
        public AdaptationRevision insert(AdaptationRevision r) {
            int next = revisions.values().stream().filter(o -> o.getAdaptationId().equals(r.getAdaptationId()))
                    .mapToInt(AdaptationRevision::getNumber).max().orElse(0) + 1;
            AdaptationRevision saved = r.toBuilder().number(next).build();
            revisions.put(saved.getId(), saved);
            return saved.toBuilder().build();
        }
        public Optional<AdaptationRevision> findById(UUID id) {
            return Optional.ofNullable(revisions.get(id)).map(r -> r.toBuilder().build());
        }
        public Map<UUID, String> findTitles(Collection<UUID> ids) {
            Map<UUID, String> titles = new HashMap<>();
            ids.stream().filter(revisions::containsKey).forEach(id -> titles.put(id, revisions.get(id).getTitle()));
            return titles;
        }
        public List<AdaptationRevision> findByAdaptation(UUID adaptationId) {
            return revisions.values().stream().filter(r -> r.getAdaptationId().equals(adaptationId))
                    .sorted(Comparator.comparingInt(AdaptationRevision::getNumber).reversed()).toList();
        }
        public List<AdaptationRevision> findPending(UUID adaptationId) {
            return findByAdaptation(adaptationId).stream().filter(r -> r.getStatus() == RevisionStatus.PROPOSED)
                    .toList();
        }
        public boolean saveEdit(AdaptationRevision r, int expected) { return conditional(r, expected); }
        public boolean saveDiscard(AdaptationRevision r, int expected) { return conditional(r, expected); }

        private boolean conditional(AdaptationRevision r, int expected) {
            AdaptationRevision stored = revisions.get(r.getId());
            if (stored.getStatus() != RevisionStatus.PROPOSED || stored.getEditVersion() != expected) {
                return false;
            }
            revisions.put(r.getId(), r.toBuilder().build());
            return true;
        }
    };

    final AdaptationGenerationRepository generationRepository = new AdaptationGenerationRepository() {
        public List<AdaptationGeneration> findCreatedBetween(Instant from, Instant to) {
            return generations.values().stream()
                    .filter(g -> !g.getCreatedAt().isBefore(from) && g.getCreatedAt().isBefore(to))
                    .sorted(Comparator.comparing(AdaptationGeneration::getCreatedAt).reversed())
                    .map(g -> g.toBuilder().build()).toList();
        }
        public AdaptationGeneration enqueue(AdaptationGeneration g) {
            Optional<AdaptationGeneration> active = generations.values().stream()
                    .filter(o -> o.getAdaptationId().equals(g.getAdaptationId()) && o.getStatus().active())
                    .findFirst();
            if (active.isPresent()) {
                return active.get().toBuilder().build();
            }
            generations.put(g.getId(), g.toBuilder().build());
            return g.toBuilder().build();
        }
        public Optional<AdaptationGeneration> findById(UUID id) {
            return Optional.ofNullable(generations.get(id)).map(g -> g.toBuilder().build());
        }
        public Optional<AdaptationGeneration> findLatest(UUID adaptationId) {
            return findByAdaptation(adaptationId).stream().findFirst();
        }
        public List<AdaptationGeneration> findByAdaptation(UUID adaptationId) {
            List<AdaptationGeneration> list = new ArrayList<>(generations.values().stream()
                    .filter(g -> g.getAdaptationId().equals(adaptationId)).map(g -> g.toBuilder().build()).toList());
            java.util.Collections.reverse(list);
            return list;
        }
        public List<AdaptationGeneration> findByAdaptations(Collection<UUID> ids) {
            return generations.values().stream().filter(g -> ids.contains(g.getAdaptationId())).toList();
        }
        public List<AdaptationGeneration> findByStatus(GenerationStatus status) {
            return generations.values().stream().filter(g -> g.getStatus() == status)
                    .map(g -> g.toBuilder().build()).toList();
        }
        public boolean claim(AdaptationGeneration g) {
            if (generations.get(g.getId()).getStatus() != GenerationStatus.QUEUED) {
                return false;
            }
            generations.put(g.getId(), g.toBuilder().build());
            return true;
        }
        public void save(AdaptationGeneration g) { generations.put(g.getId(), g.toBuilder().build()); }
        public long countCreatedSince(Instant since) {
            return generations.values().stream().filter(g -> g.getCreatedAt().isAfter(since)).count()
                    + metadataGenerations.stream().filter(g -> g.createdAt().isAfter(since)).count();
        }
    };

    // ------------------------------------------------------------------ titulos de relatos y libros
    final MetadataAdaptationRepository metadataRepository = new MetadataAdaptationRepository() {
        public List<MetadataAdaptation> findByIds(Collection<UUID> ids) {
            return metadata.values().stream().filter(m -> ids.contains(m.getId())).map(m -> m.toBuilder().build())
                    .toList();
        }
        public Optional<MetadataAdaptation> find(MetadataKind kind, UUID entityId, String locale) {
            return metadata.values().stream().filter(m -> m.getKind() == kind && m.getEntityId().equals(entityId)
                    && m.getTargetLocale().equals(locale)).findFirst().map(m -> m.toBuilder().build());
        }
        public List<MetadataAdaptation> findByEntities(MetadataKind kind, Collection<UUID> ids, String locale) {
            return metadata.values().stream().filter(m -> m.getKind() == kind && ids.contains(m.getEntityId())
                    && m.getTargetLocale().equals(locale)).map(m -> m.toBuilder().build()).toList();
        }
        public MetadataAdaptation createIfAbsent(MetadataAdaptation m) {
            return find(m.getKind(), m.getEntityId(), m.getTargetLocale()).orElseGet(() -> {
                metadata.put(m.getId(), m.toBuilder().build());
                return m.toBuilder().build();
            });
        }
        public boolean save(MetadataAdaptation m, int expectedLock) {
            if (metadata.get(m.getId()).getLockVersion() != expectedLock) {
                return false;
            }
            metadata.put(m.getId(), m.toBuilder().build());
            return true;
        }
    };

    final MetadataGenerationRepository metadataGenerationRepository = new MetadataGenerationRepository() {
        public void insert(MetadataGeneration g) {
            metadataGenerations.add(g);
        }
        public List<MetadataGeneration> findCreatedBetween(Instant from, Instant to) {
            return metadataGenerations.stream().filter(g -> !g.createdAt().isBefore(from) && g.createdAt().isBefore(to))
                    .sorted(Comparator.comparing(MetadataGeneration::createdAt).reversed()).toList();
        }
        public List<MetadataGeneration> findByAdaptations(Collection<UUID> ids) {
            return metadataGenerations.stream().filter(g -> ids.contains(g.metadataAdaptationId()))
                    .sorted(Comparator.comparing(MetadataGeneration::createdAt).reversed()).toList();
        }
    };

    final GlossaryRepository glossaryRepository = new GlossaryRepository() {
        public List<GlossaryTerm> findByTargetLocale(String locale) {
            return terms.values().stream().filter(t -> t.targetLocale().equals(locale)).toList();
        }
        public Optional<GlossaryTerm> findById(UUID id) { return Optional.ofNullable(terms.get(id)); }
        public GlossaryTerm save(GlossaryTerm t) {
            if (terms.values().stream().anyMatch(o -> !o.id().equals(t.id())
                    && o.sourceTerm().equalsIgnoreCase(t.sourceTerm()))) {
                throw co.com.canalavuuna.model.adaptation.exceptions.AdaptationException.duplicateTerm();
            }
            terms.put(t.id(), t);
            return t;
        }
        public void deleteById(UUID id) { terms.remove(id); }
    };

    final StyleGuideRepository styleGuideRepository = new StyleGuideRepository() {
        public Optional<StyleGuide> find(String locale) { return Optional.ofNullable(guides.get(locale)); }
        public boolean save(StyleGuide guide, int expected) {
            int current = guides.containsKey(guide.targetLocale()) ? guides.get(guide.targetLocale()).version() : 0;
            if (current != expected) {
                return false;
            }
            guides.put(guide.targetLocale(), guide);
            return true;
        }
    };

    static ChapterAdaptation copy(ChapterAdaptation a) {
        return a == null ? null : a.toBuilder().build();
    }

    // ------------------------------------------------------------------ codec de lineas

    /** Contenido = lineas; "---" separa escenas; el marcado de cada fragmento es la linea tal cual. */
    static final class LinesCodec implements AdaptationDocumentCodec {

        public SegmentedDocument segment(String content) {
            List<AdaptationUnit> units = new ArrayList<>();
            boolean scene = true;
            for (String line : content.split("\n")) {
                if (line.equals("---")) {
                    scene = true;
                } else if (!line.isBlank()) {
                    units.add(new AdaptationUnit("u" + (units.size() + 1), AdaptationUnit.Kind.PARAGRAPH, line, scene));
                    scene = false;
                }
            }
            return new SegmentedDocument(units, "P".repeat(units.size()));
        }

        public RebuiltDocument rebuild(String content, Map<String, String> adapted) {
            List<String> out = new ArrayList<>();
            int words = 0;
            for (AdaptationUnit unit : segment(content).units()) {
                String text = adapted.get(unit.id());
                if (text == null) {
                    throw new InvalidMarkupException("missing unit " + unit.id());
                }
                out.add(text);
                words += text.split("\\s+").length;
            }
            return new RebuiltDocument(String.join("\n", out), words);
        }

        public void validateMarkup(String markup) {
            if (markup.contains("<bad>")) {
                throw new InvalidMarkupException("unknown tag");
            }
        }

        public String plainText(String markup) {
            return markup;
        }

        /** "title=..." (si se pide) y una linea "id=texto" por fragmento. */
        public String encodeBatch(AdaptationBatch batch) {
            StringBuilder out = new StringBuilder();
            if (batch.chapterTitle() != null) {
                out.append("title=").append(batch.chapterTitle()).append('\n');
            }
            batch.units().forEach(u -> out.append(u.id()).append('=').append(u.markup()).append('\n'));
            return out.toString();
        }

        public AdaptationReply decodeReply(String text, AdaptationBatch batch) {
            Map<String, String> units = new LinkedHashMap<>();
            Map<String, String> problems = new LinkedHashMap<>();
            String title = null;
            for (String line : text.split("\n")) {
                int eq = line.indexOf('=');
                if (eq < 0) {
                    continue;
                }
                String key = line.substring(0, eq);
                String value = line.substring(eq + 1);
                if (key.equals("title")) {
                    title = value;
                } else if (batch.units().stream().noneMatch(u -> u.id().equals(key))) {
                    throw new InvalidMarkupException("unexpected unit " + key);
                } else {
                    try {
                        validateMarkup(value);
                        units.put(key, value);
                    } catch (InvalidMarkupException e) {
                        problems.put(key, "unit " + key + ": " + e.getMessage());
                    }
                }
            }
            for (AdaptationUnit u : batch.units()) {
                if (!units.containsKey(u.id()) && !problems.containsKey(u.id())) {
                    problems.put(u.id(), "missing unit " + u.id());
                }
            }
            if (batch.chapterTitle() != null && title == null) {
                throw new InvalidMarkupException("missing title");
            }
            return new AdaptationReply(title, units, problems);
        }

        /** Una linea "clave=valor" por campo (el proveedor simulado antepone "EN " a cada valor). */
        public String encodeFields(Map<String, String> fields) {
            StringBuilder out = new StringBuilder();
            fields.forEach((key, value) -> out.append(key).append('=').append(value).append('\n'));
            return out.toString();
        }

        public Map<String, String> decodeFields(String text) {
            Map<String, String> fields = new LinkedHashMap<>();
            for (String line : text.split("\n")) {
                int eq = line.indexOf('=');
                if (eq > 0) {
                    fields.put(line.substring(0, eq), line.substring(eq + 1));
                }
            }
            if (fields.isEmpty()) {
                throw new InvalidMarkupException("no fields");
            }
            return fields;
        }
    }

    // ------------------------------------------------------------------ proveedor simulado

    /**
     * "Traduce" anteponiendo "EN " a cada linea del mensaje. Se le pueden encolar fallos o respuestas a medida. Guarda
     * cada peticion para comprobar que se envio (y que no).
     */
    static final class FakeAi implements AiProvider {

        final List<AiPrompt> prompts = new ArrayList<>();
        final Deque<RuntimeException> failures = new ArrayDeque<>();
        final Deque<Function<String, String>> answers = new ArrayDeque<>();
        boolean configured = true;
        String respondingModel = "gpt-test-2026-01-01";

        public String name() { return "fake"; }

        public String model() { return "gpt-test"; }

        public boolean isConfigured() { return configured; }

        public AiCompletion complete(AiPrompt prompt) {
            prompts.add(prompt);
            if (!failures.isEmpty()) {
                throw failures.poll();
            }
            Function<String, String> answer = answers.isEmpty() ? FakeAi::translate : answers.poll();
            return new AiCompletion(answer.apply(prompt.user()), 1000, 400, respondingModel);
        }

        static String translate(String user) {
            StringBuilder out = new StringBuilder();
            for (String line : user.split("\n")) {
                int eq = line.indexOf('=');
                if (eq > 0) {
                    out.append(line, 0, eq + 1).append("EN ").append(line.substring(eq + 1)).append('\n');
                }
            }
            return out.toString();
        }

        static AiProviderException transientError() {
            return new AiProviderException("OpenAI answered 503", true);
        }
    }
}
