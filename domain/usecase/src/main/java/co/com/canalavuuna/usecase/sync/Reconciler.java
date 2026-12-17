package co.com.canalavuuna.usecase.sync;

import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.StoryText;
import co.com.canalavuuna.model.sync.ItemKind;
import co.com.canalavuuna.model.sync.ItemStatus;
import co.com.canalavuuna.model.sync.MatchCandidate;
import co.com.canalavuuna.model.sync.MatchingThresholds;
import co.com.canalavuuna.model.sync.SectionKind;
import co.com.canalavuuna.model.sync.SyncChanges;
import co.com.canalavuuna.model.sync.SyncDecision;
import co.com.canalavuuna.model.sync.SyncItem;
import co.com.canalavuuna.model.sync.SyncNotice;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Compara el documento con lo que hay en la web y clasifica cada libro y capitulo: nuevo, modificado, sin cambios,
 * ausente o en conflicto.
 *
 * <p>Reglas (conservadoras a proposito):
 * <ul>
 *   <li>Un capitulo se empareja sin preguntar solo si su texto se parece lo bastante ({@code matchContent}), la
 *   puntuacion combinada (texto, titulo, numero) llega a {@code matchScore} y le saca {@code margin} al segundo mejor.
 *   Un identificador persistente del documento (marcador "ca-uuid") tambien empareja.</li>
 *   <li>Con textos muy cortos el parecido no es fiable: solo se empareja si coinciden titulo y numero.</li>
 *   <li>Si un capitulo de la web parece dividido en dos del documento, o dos de la web parecen fusionados en uno, todos
 *   quedan en conflicto.</li>
 *   <li>Nunca se crea un capitulo nuevo sin preguntar si existe un candidato razonable (texto o titulo parecido,
 *   incluso en otro libro): queda en conflicto. Una reescritura grande con el mismo titulo y numero tambien.</li>
 *   <li>Lo que esta en la web y no en el documento es ausente: se informa y nunca se borra.</li>
 * </ul>
 */
public final class Reconciler {

    /** Un libro del documento con sus capitulos ya convertidos. */
    public record DocBook(String key, SectionKind kind, Integer number, String title, List<DocChapter> chapters,
                          List<SyncNotice> notices) {
    }

    /** Un capitulo del documento. {@code number}: el que declara o, si no, su posicion. */
    public record DocChapter(String key, int ordinal, int number, String title, String anchor, int words,
                             String canonical, Set<String> images, TextFingerprint fingerprint,
                             List<SyncNotice> notices) {
    }

    /** Un libro de la web. {@code number}: posicion entre los libros normales (1, 2...), 0 en prologo y epilogo. */
    public record WebBook(UUID id, BookKind kind, int number, String title, Instant updatedAt,
                          List<WebChapter> chapters) {
    }

    /** Un capitulo de la web. {@code number}: su posicion en el libro (1, 2...). */
    public record WebChapter(UUID id, UUID bookId, String title, String slug, int number, int version,
                             String publication, int words, String canonical, Set<String> images,
                             TextFingerprint fingerprint) {
    }

    public record Result(List<SyncItem> items, boolean orderDiffers) {
    }

    private static final double SURE_TITLE = 0.8;
    private static final double SURE_SHORT_TITLE = 0.9;
    private static final double BOOK_CONTENT_SURE = 0.6;
    private static final double BOOK_CONTENT_WITH_TITLE = 0.3;
    private static final double BOOK_CHAPTER_MATCH = 0.5;
    private static final double BOOK_REASONABLE_TITLE = 0.5;
    private static final double PREFILTER = 0.05;
    private static final int LARGE_DROP_MIN_WORDS = 200;
    public static final String DRAFT = "DRAFT";
    /** Aviso de un elemento que el administrador decidio no aplicar. */
    public static final String EXCLUDED_BY_ADMIN = "EXCLUDED_BY_ADMIN";
    private static final String SURE = "SURE";
    private static final String OTHER_BOOK = "OTHER_BOOK";
    private static final String MATCHED_BY_ADMIN = "MATCHED_BY_ADMIN";

    private final MatchingThresholds t;

    public Reconciler(MatchingThresholds thresholds) {
        this.t = thresholds;
    }

    public Result reconcile(List<DocBook> doc, List<WebBook> web, Map<String, SyncDecision> decisions) {
        Map<UUID, WebBook> webBooks = new LinkedHashMap<>();
        Map<UUID, WebChapter> webChapters = new HashMap<>();
        web.forEach(b -> {
            webBooks.put(b.id(), b);
            b.chapters().forEach(c -> webChapters.put(c.id(), c));
        });
        Map<String, BookMatch> books = matchBooks(doc, web, decisions);
        List<SyncItem> items = new ArrayList<>();
        Set<UUID> matchedBooks = new HashSet<>();
        Set<UUID> matchedChapters = new HashSet<>();
        boolean orderDiffers = false;
        for (DocBook section : doc) {
            BookMatch match = books.get(section.key());
            SyncItem bookItem = bookItem(section, match, webBooks, decisions.get(section.key()));
            items.add(bookItem);
            if (match.target != null) {
                matchedBooks.add(match.target.id());
            }
            ChapterResult chapters = matchChapters(section, match, bookItem, web, webChapters, decisions);
            items.addAll(chapters.items);
            matchedChapters.addAll(chapters.matched);
            orderDiffers |= chapters.orderDiffers;
        }
        for (WebBook book : web) {
            boolean bookMatched = matchedBooks.contains(book.id());
            if (!bookMatched) {
                items.add(absentBook(book));
            }
            String parentKey = bookMatched ? keyOfBook(books, book.id()) : "a-" + book.id();
            book.chapters().stream().filter(c -> !matchedChapters.contains(c.id()))
                    .forEach(c -> items.add(absentChapter(c, book, parentKey)));
        }
        return new Result(items, orderDiffers);
    }

    /** Libro de la web que no esta en el documento (no se toca). */
    private static SyncItem absentBook(WebBook book) {
        return new SyncItem("a-" + book.id(), ItemKind.BOOK, ItemStatus.ABSENT, null, book.title(),
                book.number() == 0 ? null : book.number(), book.id(), book.title(), null, null,
                book.updatedAt(), null, List.of(), false, false, null, List.of());
    }

    /** Capitulo de la web que no esta en el documento (no se toca). */
    private static SyncItem absentChapter(WebChapter chapter, WebBook book, String parentKey) {
        return new SyncItem("a-" + chapter.id(), ItemKind.CHAPTER, ItemStatus.ABSENT, parentKey,
                chapter.title(), chapter.number(), chapter.id(), chapter.title(), book.id(),
                chapter.version(), null, chapter.publication(), List.of(), false, false, null, List.of());
    }

    private static String keyOfBook(Map<String, BookMatch> books, UUID bookId) {
        return books.entrySet().stream().filter(e -> e.getValue().target != null
                && e.getValue().target.id().equals(bookId)).map(Map.Entry::getKey).findFirst().orElse(null);
    }

    // --------------------------------------------------------------------------------------------------- libros

    private static final class BookMatch {
        WebBook target;
        boolean byAdmin;
        boolean conflict;
        boolean forcedNew;
        final List<MatchCandidate> candidates = new ArrayList<>();
    }

    private Map<String, BookMatch> matchBooks(List<DocBook> doc, List<WebBook> web,
                                              Map<String, SyncDecision> decisions) {
        Map<String, BookMatch> result = new LinkedHashMap<>();
        Set<UUID> reserved = new HashSet<>();
        // Primero lo que decidio el administrador.
        for (DocBook section : doc) {
            BookMatch match = new BookMatch();
            result.put(section.key(), match);
            applyBookDecision(section, match, decisions.get(section.key()), web, reserved);
        }
        Map<UUID, List<String>> claims = new HashMap<>();
        for (DocBook section : doc) {
            BookMatch match = result.get(section.key());
            if (match.target == null && !match.forcedNew) {
                autoMatchBook(section, match, web, reserved);
            }
            if (match.target != null && !match.byAdmin) {
                claims.computeIfAbsent(match.target.id(), k -> new ArrayList<>()).add(section.key());
            }
        }
        // Dos libros del documento no pueden ser el mismo de la web.
        claims.values().stream().filter(keys -> keys.size() > 1).flatMap(List::stream).forEach(k -> {
            BookMatch m = result.get(k);
            m.target = null;
            m.conflict = true;
        });
        return result;
    }

    private static void applyBookDecision(DocBook section, BookMatch match, SyncDecision decision, List<WebBook> web,
                                          Set<UUID> reserved) {
        if (decision == null || decision.matchTo() == null) {
            return;
        }
        if (SyncDecision.NEW.equals(decision.matchTo())) {
            match.forcedNew = true;
            return;
        }
        UUID id = UUID.fromString(decision.matchTo());
        web.stream().filter(b -> b.id().equals(id) && b.kind() == section.kind().bookKind()
                && !reserved.contains(id)).findFirst().ifPresent(b -> {
                    match.target = b;
                    match.byAdmin = true;
                    reserved.add(id);
                });
    }

    /** Empareja un libro sin decision: el prologo y el epilogo con el suyo; los libros solo si es seguro. */
    private void autoMatchBook(DocBook section, BookMatch match, List<WebBook> web, Set<UUID> reserved) {
        List<WebBook> sameKind = web.stream().filter(b -> b.kind() == section.kind().bookKind()
                && !reserved.contains(b.id())).toList();
        if (section.kind() != SectionKind.BOOK) {
            // Prologo y epilogo son unicos en un relato.
            match.target = sameKind.isEmpty() ? null : sameKind.getFirst();
            return;
        }
        List<WebBook> sure = new ArrayList<>();
        for (WebBook book : sameKind) {
            MatchCandidate candidate = bookCandidate(section, book);
            if (candidate == null) {
                continue;
            }
            match.candidates.add(candidate);
            if (SURE.equals(candidate.reason())) {
                sure.add(book);
            }
        }
        match.candidates.sort(Comparator.comparingDouble(MatchCandidate::score).reversed());
        if (sure.size() == 1) {
            match.target = sure.getFirst();
        } else if (!match.candidates.isEmpty()) {
            match.conflict = true;
        }
    }

    /** El libro de la web como candidato (null si no se parece lo bastante). */
    private MatchCandidate bookCandidate(DocBook section, WebBook book) {
        double title = section.title() == null ? 0 : SyncText.titleSimilarity(section.title(), book.title());
        boolean number = section.number() != null && section.number() == book.number();
        double content = bookContent(section, book);
        boolean isSure = (number && title >= SURE_TITLE) || (title >= SURE_TITLE
                && content >= BOOK_CONTENT_WITH_TITLE) || content >= BOOK_CONTENT_SURE;
        boolean reasonable = number || title >= BOOK_REASONABLE_TITLE || content >= t.candidateContent();
        if (!isSure && !reasonable) {
            return null;
        }
        String reason;
        if (isSure) {
            reason = SURE;
        } else if (number && title < BOOK_REASONABLE_TITLE) {
            reason = "NUMBER_ONLY";
        } else {
            reason = "PARTIAL";
        }
        return new MatchCandidate(book.id(), book.title(), null, null, combined(content, title, number), content,
                title, number, reason);
    }

    /** Fraccion de los capitulos del libro del documento cuyo texto aparece en el libro de la web. */
    private double bookContent(DocBook section, WebBook book) {
        int measured = 0;
        int found = 0;
        for (DocChapter chapter : section.chapters()) {
            if (chapter.words() >= t.minWordsForContent()) {
                measured++;
                if (book.chapters().stream().anyMatch(web -> sameText(chapter, web))) {
                    found++;
                }
            }
        }
        return measured == 0 ? 0 : (double) found / measured;
    }

    private boolean sameText(DocChapter chapter, WebChapter web) {
        return web.words() >= t.minWordsForContent()
                && chapter.fingerprint().estimate(web.fingerprint()) >= PREFILTER
                && chapter.fingerprint().similarity(web.fingerprint()) >= BOOK_CHAPTER_MATCH;
    }

    private SyncItem bookItem(DocBook section, BookMatch match, Map<UUID, WebBook> webBooks, SyncDecision decision) {
        List<SyncNotice> notices = new ArrayList<>(section.notices());
        String title = section.title() != null ? section.title() : defaultBookTitle(section);
        boolean include = decision == null || decision.include() == null || decision.include();
        if (!include) {
            notices.add(SyncNotice.info(EXCLUDED_BY_ADMIN, null));
        }
        if (match.byAdmin) {
            notices.add(SyncNotice.info(MATCHED_BY_ADMIN, null));
        }
        if (match.target != null) {
            return matchedBookItem(section, match, title, include, notices);
        }
        if (match.conflict) {
            notices.add(SyncNotice.warning("BOOK_AMBIGUOUS", null));
            return new SyncItem(section.key(), ItemKind.BOOK, ItemStatus.CONFLICT, null, title, section.number(),
                    null, null, null, null, null, null, match.candidates, false, false, null, notices);
        }
        return newBookItem(section, match, webBooks, title, include, notices);
    }

    private static SyncItem matchedBookItem(DocBook section, BookMatch match, String title, boolean include,
                                            List<SyncNotice> notices) {
        WebBook target = match.target;
        boolean differs = section.title() != null
                && !SyncText.normalize(section.title()).equals(SyncText.normalize(target.title()));
        // Solo los libros se renombran; el prologo y el epilogo conservan su titulo.
        boolean rename = section.kind() == SectionKind.BOOK && differs;
        if (section.kind() != SectionKind.BOOK && differs) {
            notices.add(SyncNotice.info("SPECIAL_BOOK_TITLE_KEPT", section.title()));
        }
        ItemStatus status = rename ? ItemStatus.MODIFIED : ItemStatus.UNCHANGED;
        SyncChanges changes = new SyncChanges(target.title(), rename ? title : target.title(), null, null, 0, 0,
                false, 0, 0, 0);
        return new SyncItem(section.key(), ItemKind.BOOK, status, null, title, section.number(), target.id(),
                target.title(), null, null, target.updatedAt(), null, match.candidates,
                rename && include && !hasError(notices), false, changes, notices);
    }

    private static SyncItem newBookItem(DocBook section, BookMatch match, Map<UUID, WebBook> webBooks, String title,
                                        boolean include, List<SyncNotice> notices) {
        if (match.forcedNew) {
            notices.add(SyncNotice.info("CREATED_BY_ADMIN", null));
        }
        if (section.kind() != SectionKind.BOOK && webBooks.values().stream()
                .anyMatch(b -> b.kind() == section.kind().bookKind())) {
            notices.add(SyncNotice.error("SPECIAL_BOOK_EXISTS", null));
        }
        String name = title.length() > StoryText.MAX_TITLE ? title.substring(0, StoryText.MAX_TITLE).strip() : title;
        SyncChanges changes = new SyncChanges(null, name, null, SyncText.slugify(name, StoryText.MAX_SLUG), 0, 0,
                false, 0, 0, 0);
        return new SyncItem(section.key(), ItemKind.BOOK, ItemStatus.NEW, null, name, section.number(), null, null,
                null, null, null, null, match.candidates, include && !hasError(notices), false, changes, notices);
    }

    private static String defaultBookTitle(DocBook section) {
        return switch (section.kind()) {
            case PROLOGUE -> "Prólogo";
            case EPILOGUE -> "Epílogo";
            case BOOK -> "Libro " + (section.number() == null ? "" : section.number());
        };
    }

    // ------------------------------------------------------------------------------------------------ capitulos

    private static final class ChapterResult {
        final List<SyncItem> items = new ArrayList<>();
        final Set<UUID> matched = new HashSet<>();
        boolean orderDiffers;
    }

    /**
     * @param content parecido de los textos (Jaccard)
     * @param overlap fraccion del texto mas corto que esta en el otro (solo dentro del libro): una parte grande
     *                conservada hace razonable al candidato aunque el parecido global sea bajo
     */
    private record Pair(DocChapter doc, WebChapter web, double content, double overlap, double title, boolean number,
                        double score, boolean reliable) {
    }

    private ChapterResult matchChapters(DocBook section, BookMatch match, SyncItem bookItem, List<WebBook> web,
                                        Map<UUID, WebChapter> webChapters, Map<String, SyncDecision> decisions) {
        ChapterMatcher matcher = new ChapterMatcher(section, match.target, bookItem, web, decisions);
        matcher.applyDecisions();
        matcher.scorePairs();
        matcher.applyAnchors(webChapters);
        matcher.assignSure();
        matcher.detectSplitsAndMerges();
        matcher.collectCandidates();
        return matcher.items();
    }

    /** Empareja los capitulos de un libro del documento con los de su libro en la web, por pasos. */
    private final class ChapterMatcher {
        final DocBook section;
        final WebBook book;
        final SyncItem bookItem;
        final Map<String, SyncDecision> decisions;
        final List<WebChapter> pool;
        final List<WebChapter> elsewhere;
        final Map<String, WebChapter> assigned = new HashMap<>();
        final Map<String, String> adminChoice = new HashMap<>();
        final Set<UUID> taken = new HashSet<>();
        final Map<String, List<SyncNotice>> extra = new HashMap<>();
        final Map<String, List<MatchCandidate>> candidates = new HashMap<>();
        final Set<String> conflicts = new HashSet<>();
        final List<Pair> pairs = new ArrayList<>();
        final ChapterResult result = new ChapterResult();
        int lastMatchedNumber;

        ChapterMatcher(DocBook section, WebBook book, SyncItem bookItem, List<WebBook> web,
                       Map<String, SyncDecision> decisions) {
            this.section = section;
            this.book = book;
            this.bookItem = bookItem;
            this.decisions = decisions;
            this.pool = book == null ? List.of() : book.chapters();
            this.elsewhere = web.stream().filter(b -> book == null || !b.id().equals(book.id()))
                    .flatMap(b -> b.chapters().stream()).toList();
        }

        private void note(String key, SyncNotice notice) {
            extra.computeIfAbsent(key, k -> new ArrayList<>()).add(notice);
        }

        /**
         * 1) Decisiones del administrador (solo con el libro ya emparejado: mover capitulos entre libros es
         * reorganizar, que no esta en esta version).
         */
        void applyDecisions() {
            if (book == null) {
                return;
            }
            for (DocChapter chapter : section.chapters()) {
                SyncDecision decision = decisions.get(chapter.key());
                String choice = decision == null ? null : decision.matchTo();
                if (SyncDecision.NEW.equals(choice)) {
                    adminChoice.put(chapter.key(), SyncDecision.NEW);
                } else if (choice != null) {
                    UUID id = UUID.fromString(choice);
                    Optional<WebChapter> target = pool.stream().filter(c -> c.id().equals(id)).findFirst();
                    if (target.isPresent() && taken.add(id)) {
                        assigned.put(chapter.key(), target.get());
                        adminChoice.put(chapter.key(), id.toString());
                    }
                }
            }
        }

        /** 2) Puntuaciones de todos los pares del libro. */
        void scorePairs() {
            for (DocChapter chapter : section.chapters()) {
                for (WebChapter candidate : pool) {
                    pairs.add(pair(chapter, candidate, true));
                }
            }
        }

        /** 3) Identificador persistente del documento. */
        void applyAnchors(Map<UUID, WebChapter> webChapters) {
            section.chapters().stream()
                    .filter(c -> c.anchor() != null && !adminChoice.containsKey(c.key()))
                    .forEach(chapter -> applyAnchor(chapter, webChapters));
        }

        private void applyAnchor(DocChapter chapter, Map<UUID, WebChapter> webChapters) {
            UUID id = UUID.fromString(chapter.anchor().substring(3));
            WebChapter target = webChapters.get(id);
            if (target == null) {
                note(chapter.key(), SyncNotice.warning("ANCHOR_UNKNOWN", chapter.anchor()));
            } else if (book != null && target.bookId().equals(book.id()) && taken.add(id)) {
                assigned.put(chapter.key(), target);
                note(chapter.key(), SyncNotice.info("MATCHED_BY_ANCHOR", null));
            } else {
                conflicts.add(chapter.key());
                candidates.put(chapter.key(), List.of(candidate(quickPair(chapter, target), OTHER_BOOK)));
            }
        }

        /** 4) Emparejamientos seguros, del mas fuerte al mas debil, cada uno una sola vez. */
        void assignSure() {
            if (book == null) {
                return;
            }
            pairs.stream().filter(Reconciler.this::isSure)
                    .filter(p -> hasMargin(p, pairs))
                    .sorted(Comparator.comparingDouble(Pair::score).reversed())
                    .forEach(p -> {
                        if (isOpen(p.doc().key()) && taken.add(p.web().id())) {
                            assigned.put(p.doc().key(), p.web());
                        }
                    });
        }

        private boolean isOpen(String key) {
            return !assigned.containsKey(key) && !conflicts.contains(key) && !adminChoice.containsKey(key);
        }

        /** 5) Divisiones y fusiones: todos los implicados quedan en conflicto (salvo decision del administrador). */
        void detectSplitsAndMerges() {
            for (WebChapter target : pool) {
                List<DocChapter> parts = section.chapters().stream()
                        .filter(c -> !adminChoice.containsKey(c.key()) && c.words() >= t.minWordsForContent())
                        .filter(c -> c.fingerprint().containedIn(target.fingerprint()) >= t.splitContainment())
                        .toList();
                if (parts.size() >= 2) {
                    parts.forEach(part -> toConflict(part.key(), SyncNotice.warning("POSSIBLE_SPLIT",
                            target.title())));
                }
            }
            section.chapters().stream()
                    .filter(c -> !adminChoice.containsKey(c.key()) && c.words() >= t.minWordsForContent())
                    .forEach(this::detectMerge);
        }

        private void detectMerge(DocChapter chapter) {
            List<WebChapter> merged = pool.stream().filter(w -> w.words() >= t.minWordsForContent())
                    .filter(w -> w.fingerprint().containedIn(chapter.fingerprint()) >= t.splitContainment())
                    .toList();
            if (merged.size() >= 2) {
                toConflict(chapter.key(), SyncNotice.warning("POSSIBLE_MERGE",
                        String.join(", ", merged.stream().map(WebChapter::title).toList())));
            }
        }

        private void toConflict(String key, SyncNotice notice) {
            unassign(key, assigned, taken);
            conflicts.add(key);
            note(key, notice);
        }

        /** 6) Lo que queda: con un candidato razonable es conflicto; sin ninguno, nuevo. */
        void collectCandidates() {
            section.chapters().stream()
                    .filter(c -> !assigned.containsKey(c.key()) || conflicts.contains(c.key()))
                    .forEach(this::collectCandidates);
        }

        private void collectCandidates(DocChapter chapter) {
            List<MatchCandidate> list = new ArrayList<>(candidates.getOrDefault(chapter.key(), List.of()));
            pairs.stream().filter(p -> p.doc() == chapter && isReasonable(p))
                    .forEach(p -> list.add(candidate(p, reasonOf(p))));
            elsewhere.stream().map(other -> quickPair(chapter, other))
                    .filter(p -> p.reliable() && p.content() >= t.matchContent())
                    .forEach(p -> list.add(candidate(p, OTHER_BOOK)));
            list.sort(Comparator.comparingDouble(MatchCandidate::score).reversed());
            candidates.put(chapter.key(), dedupe(list));
            if (!list.isEmpty()) {
                conflicts.add(chapter.key());
            }
        }

        /** 7) Elementos. */
        ChapterResult items() {
            section.chapters().forEach(chapter -> result.items.add(item(chapter)));
            return result;
        }

        private SyncItem item(DocChapter chapter) {
            SyncDecision decision = decisions.get(chapter.key());
            boolean include = decision == null || decision.include() == null || decision.include();
            boolean updateSlug = decision != null && Boolean.TRUE.equals(decision.updateSlug());
            List<SyncNotice> notices = new ArrayList<>(chapter.notices());
            notices.addAll(extra.getOrDefault(chapter.key(), List.of()));
            if (!include) {
                // Lo ve la pagina (tambien tras recargar): un conflicto excluido a mano ya esta resuelto.
                notices.add(SyncNotice.info(EXCLUDED_BY_ADMIN, null));
            }
            List<MatchCandidate> chapterCandidates = candidates.getOrDefault(chapter.key(), List.of());
            String choice = adminChoice.get(chapter.key());
            if (bookItem.status() == ItemStatus.CONFLICT) {
                notices.add(SyncNotice.warning("BOOK_UNRESOLVED", null));
                return chapterItem(chapter, section, ItemStatus.CONFLICT, false, false, chapterCandidates,
                        notices);
            }
            if (choice == null && conflicts.contains(chapter.key())) {
                return chapterItem(chapter, section, ItemStatus.CONFLICT, false, false, chapterCandidates,
                        notices);
            }
            WebChapter target = SyncDecision.NEW.equals(choice) ? null : assigned.get(chapter.key());
            if (choice != null) {
                notices.add(adminNotice(choice, chapterCandidates));
            }
            if (target != null) {
                result.matched.add(target.id());
                if (target.number() < lastMatchedNumber) {
                    result.orderDiffers = true;
                }
                lastMatchedNumber = Math.max(lastMatchedNumber, target.number());
                return matchedItem(chapter, section, target, include, updateSlug, chapterCandidates, notices);
            }
            return newChapterItem(chapter, include, chapterCandidates, notices);
        }

        private SyncNotice adminNotice(String choice, List<MatchCandidate> chapterCandidates) {
            if (!SyncDecision.NEW.equals(choice)) {
                return SyncNotice.info(MATCHED_BY_ADMIN, null);
            }
            return chapterCandidates.isEmpty() ? SyncNotice.info("CREATED_BY_ADMIN", null)
                    : SyncNotice.warning("CREATED_DESPITE_CANDIDATES", null);
        }

        private SyncItem newChapterItem(DocChapter chapter, boolean include, List<MatchCandidate> chapterCandidates,
                                        List<SyncNotice> notices) {
            if (chapter.words() == 0) {
                notices.add(SyncNotice.warning("EMPTY_CHAPTER", null));
            }
            if (book != null) {
                // Los nuevos van al final del libro: el orden del documento no se aplica en esta version.
                notices.add(SyncNotice.info("APPENDED_AT_END", null));
            }
            boolean parentOk = bookItem.status() != ItemStatus.NEW || bookItem.included();
            if (!parentOk) {
                notices.add(SyncNotice.warning("PARENT_EXCLUDED", null));
            }
            return chapterItem(chapter, section, ItemStatus.NEW, include && parentOk && !hasError(notices),
                    false, chapterCandidates, notices);
        }

        private SyncItem matchedItem(DocChapter chapter, DocBook section, WebChapter target, boolean include,
                                     boolean updateSlug, List<MatchCandidate> candidates, List<SyncNotice> notices) {
            boolean titleChanged = !chapter.title().equals(target.title());
            boolean contentChanged = !chapter.canonical().equals(target.canonical());
            if (!titleChanged && !contentChanged) {
                return new SyncItem(chapter.key(), ItemKind.CHAPTER, ItemStatus.UNCHANGED, section.key(),
                        chapter.title(), chapter.ordinal(), target.id(), target.title(), target.bookId(),
                        target.version(), null, target.publication(), candidates, false, false,
                        changes(chapter, target, false), notices);
            }
            boolean published = !DRAFT.equals(target.publication());
            if (published && chapter.words() == 0) {
                notices.add(SyncNotice.error("EMPTY_PUBLISHED", null));
            }
            if (target.words() >= LARGE_DROP_MIN_WORDS && chapter.words() < target.words() * t.largeDropRatio()) {
                notices.add(SyncNotice.warning("LARGE_WORD_DROP", target.words() + " -> " + chapter.words()));
            }
            long removed = target.images().stream().filter(src -> !chapter.images().contains(src)).count();
            if (removed > 0) {
                notices.add(SyncNotice.warning("IMAGES_REMOVED", String.valueOf(removed)));
            }
            if (titleChanged && !updateSlug) {
                notices.add(SyncNotice.info("SLUG_KEPT", target.slug()));
            }
            if (titleChanged && updateSlug && published) {
                notices.add(SyncNotice.warning("PUBLISHED_SLUG_CHANGES", target.slug()));
            }
            return new SyncItem(chapter.key(), ItemKind.CHAPTER, ItemStatus.MODIFIED, section.key(), chapter.title(),
                    chapter.ordinal(), target.id(), target.title(), target.bookId(), target.version(), null,
                    target.publication(), candidates, include && !hasError(notices), updateSlug && titleChanged,
                    changes(chapter, target, updateSlug && titleChanged), notices);
        }

        private static SyncChanges changes(DocChapter chapter, WebChapter target, boolean newSlug) {
            int kept = (int) target.images().stream().filter(chapter.images()::contains).count();
            int added = (int) chapter.images().stream().filter(src -> !target.images().contains(src)).count();
            int removed = target.images().size() - kept;
            return new SyncChanges(target.title(), chapter.title(), target.slug(),
                    newSlug ? SyncText.slugify(chapter.title(), StoryText.MAX_SLUG) : target.slug(), target.words(),
                    chapter.words(), !chapter.canonical().equals(target.canonical()), kept, added, removed);
        }

        private static SyncItem chapterItem(DocChapter chapter, DocBook section, ItemStatus status, boolean include,
                                            boolean updateSlug, List<MatchCandidate> candidates,
                                            List<SyncNotice> notices) {
            SyncChanges changes = status == ItemStatus.NEW ? new SyncChanges(null, chapter.title(), null,
                    SyncText.slugify(chapter.title(), StoryText.MAX_SLUG), 0, chapter.words(), true, 0,
                    chapter.images().size(), 0) : null;
            return new SyncItem(chapter.key(), ItemKind.CHAPTER, status, section.key(), chapter.title(),
                    chapter.ordinal(), null, null, null, null, null, null, candidates,
                    include, updateSlug, changes, notices);
        }

        private Pair quickPair(DocChapter doc, WebChapter web) {
            return pair(doc, web, false);
        }

        /** El par le saca suficiente ventaja al segundo mejor, tanto para el capitulo del documento como el de la web. */
        private boolean hasMargin(Pair p, List<Pair> pairs) {
            for (Pair other : pairs) {
                if (other == p) {
                    continue;
                }
                boolean rival = other.doc() == p.doc() || other.web() == p.web();
                if (rival && p.score() - other.score() < t.margin() && (isSure(other) || isReasonable(other))) {
                    return false;
                }
            }
            return true;
        }

        private String reasonOf(Pair p) {
            if (p.reliable() && p.content() < t.matchContent() && p.title() >= t.candidateTitle() && p.number()) {
                return "REWRITE";
            }
            if (p.title() >= t.candidateTitle() && (!p.reliable() || p.content() < t.candidateContent())) {
                return "SAME_TITLE";
            }
            if (p.content() < t.candidateContent() && p.overlap() >= t.candidateContent()) {
                return "SHARED_TEXT";
            }
            return "SIMILAR_TEXT";
        }
    }

    /**
     * {@code exact}: mide tambien cuanto texto comparten aunque el parecido global sea bajo (dentro del mismo libro).
     * Sin el, un filtro rapido descarta los pares claramente distintos (para buscar en otros libros).
     */
    private Pair pair(DocChapter doc, WebChapter web, boolean exact) {
        boolean reliable = doc.words() >= t.minWordsForContent() && web.words() >= t.minWordsForContent();
        double content = 0;
        double overlap = 0;
        if (reliable && (exact || doc.fingerprint().estimate(web.fingerprint()) >= PREFILTER)) {
            content = doc.fingerprint().similarity(web.fingerprint());
            if (exact) {
                overlap = Math.max(doc.fingerprint().containedIn(web.fingerprint()),
                        web.fingerprint().containedIn(doc.fingerprint()));
            }
        }
        double title = SyncText.titleSimilarity(doc.title(), web.title());
        boolean number = doc.number() == web.number();
        double score = reliable ? combined(content, title, number) : titleOnly(title, number);
        return new Pair(doc, web, content, overlap, title, number, score, reliable);
    }

    /** Parecido de dos textos demasiado cortos para comparar su contenido: solo titulo y numero. */
    private double titleOnly(double title, boolean number) {
        double numberScore = number ? 1 : 0;
        return (t.titleWeight() * title + t.numberWeight() * numberScore)
                / Math.max(1e-9, t.titleWeight() + t.numberWeight());
    }

    private double combined(double content, double title, boolean number) {
        double total = t.contentWeight() + t.titleWeight() + t.numberWeight();
        return (t.contentWeight() * content + t.titleWeight() * title + t.numberWeight() * (number ? 1 : 0)) / total;
    }

    private boolean isSure(Pair p) {
        if (p.reliable()) {
            return p.content() >= t.matchContent() && p.score() >= t.matchScore();
        }
        // Textos cortos (o vacios): solo con el mismo titulo y numero.
        return p.title() >= SURE_SHORT_TITLE && p.number();
    }

    private boolean isReasonable(Pair p) {
        return (p.reliable() && (p.content() >= t.candidateContent() || p.overlap() >= t.candidateContent()))
                || p.title() >= t.candidateTitle();
    }

    private static MatchCandidate candidate(Pair p, String reason) {
        return new MatchCandidate(p.web().id(), p.web().title(), p.web().bookId(), null, p.score(), p.content(),
                p.title(), p.number(), reason);
    }

    private static List<MatchCandidate> dedupe(List<MatchCandidate> list) {
        Map<UUID, MatchCandidate> unique = new LinkedHashMap<>();
        list.forEach(c -> unique.putIfAbsent(c.targetId(), c));
        return List.copyOf(unique.values());
    }

    private static void unassign(String key, Map<String, WebChapter> assigned, Set<UUID> taken) {
        WebChapter previous = assigned.remove(key);
        if (previous != null) {
            taken.remove(previous.id());
        }
    }

    private static boolean hasError(List<SyncNotice> notices) {
        return notices.stream().anyMatch(n -> n.level() == co.com.canalavuuna.model.sync.NoticeLevel.ERROR);
    }
}
