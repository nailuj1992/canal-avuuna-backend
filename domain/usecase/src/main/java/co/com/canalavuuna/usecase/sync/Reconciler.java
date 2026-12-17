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
            if (!matchedBooks.contains(book.id())) {
                items.add(new SyncItem("a-" + book.id(), ItemKind.BOOK, ItemStatus.ABSENT, null, book.title(),
                        book.number() == 0 ? null : book.number(), book.id(), book.title(), null, null,
                        book.updatedAt(), null, List.of(), false, false, null, List.of()));
            }
            for (WebChapter chapter : book.chapters()) {
                if (!matchedChapters.contains(chapter.id())) {
                    items.add(new SyncItem("a-" + chapter.id(), ItemKind.CHAPTER, ItemStatus.ABSENT,
                            matchedBooks.contains(book.id()) ? keyOfBook(books, book.id()) : "a-" + book.id(),
                            chapter.title(), chapter.number(), chapter.id(), chapter.title(), book.id(),
                            chapter.version(), null, chapter.publication(), List.of(), false, false, null,
                            List.of()));
                }
            }
        }
        return new Result(items, orderDiffers);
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
            SyncDecision decision = decisions.get(section.key());
            if (decision == null || decision.matchTo() == null) {
                continue;
            }
            if (SyncDecision.NEW.equals(decision.matchTo())) {
                match.forcedNew = true;
            } else {
                UUID id = UUID.fromString(decision.matchTo());
                web.stream().filter(b -> b.id().equals(id) && b.kind() == section.kind().bookKind()
                        && !reserved.contains(id)).findFirst().ifPresent(b -> {
                            match.target = b;
                            match.byAdmin = true;
                            reserved.add(id);
                        });
            }
        }
        Map<UUID, List<String>> claims = new HashMap<>();
        for (DocBook section : doc) {
            BookMatch match = result.get(section.key());
            if (match.target != null || match.forcedNew) {
                continue;
            }
            List<WebBook> sameKind = web.stream().filter(b -> b.kind() == section.kind().bookKind()
                    && !reserved.contains(b.id())).toList();
            if (section.kind() != SectionKind.BOOK) {
                // Prologo y epilogo son unicos en un relato.
                if (!sameKind.isEmpty()) {
                    match.target = sameKind.getFirst();
                    claims.computeIfAbsent(match.target.id(), k -> new ArrayList<>()).add(section.key());
                }
                continue;
            }
            List<WebBook> sure = new ArrayList<>();
            for (WebBook book : sameKind) {
                double title = section.title() == null ? 0 : SyncText.titleSimilarity(section.title(), book.title());
                boolean number = section.number() != null && section.number() == book.number();
                double content = bookContent(section, book);
                boolean isSure = (number && title >= SURE_TITLE) || (title >= SURE_TITLE
                        && content >= BOOK_CONTENT_WITH_TITLE) || content >= BOOK_CONTENT_SURE;
                boolean reasonable = number || title >= BOOK_REASONABLE_TITLE || content >= t.candidateContent();
                if (isSure) {
                    sure.add(book);
                }
                if (isSure || reasonable) {
                    match.candidates.add(new MatchCandidate(book.id(), book.title(), null, null,
                            combined(content, title, number), content, title, number,
                            isSure ? "SURE" : number && title < BOOK_REASONABLE_TITLE ? "NUMBER_ONLY"
                                    : "PARTIAL"));
                }
            }
            match.candidates.sort(Comparator.comparingDouble(MatchCandidate::score).reversed());
            if (sure.size() == 1) {
                match.target = sure.getFirst();
                claims.computeIfAbsent(match.target.id(), k -> new ArrayList<>()).add(section.key());
            } else if (!match.candidates.isEmpty()) {
                match.conflict = true;
            }
        }
        // Dos libros del documento no pueden ser el mismo de la web.
        claims.forEach((id, keys) -> {
            if (keys.size() > 1) {
                keys.forEach(k -> {
                    BookMatch m = result.get(k);
                    m.target = null;
                    m.conflict = true;
                });
            }
        });
        return result;
    }

    /** Fraccion de los capitulos del libro del documento cuyo texto aparece en el libro de la web. */
    private double bookContent(DocBook section, WebBook book) {
        int measured = 0;
        int found = 0;
        for (DocChapter chapter : section.chapters()) {
            if (chapter.words() < t.minWordsForContent()) {
                continue;
            }
            measured++;
            for (WebChapter web : book.chapters()) {
                if (web.words() >= t.minWordsForContent()
                        && chapter.fingerprint().estimate(web.fingerprint()) >= PREFILTER
                        && chapter.fingerprint().similarity(web.fingerprint()) >= BOOK_CHAPTER_MATCH) {
                    found++;
                    break;
                }
            }
        }
        return measured == 0 ? 0 : (double) found / measured;
    }

    private SyncItem bookItem(DocBook section, BookMatch match, Map<UUID, WebBook> webBooks, SyncDecision decision) {
        List<SyncNotice> notices = new ArrayList<>(section.notices());
        String title = section.title() != null ? section.title() : defaultBookTitle(section);
        boolean include = decision == null || decision.include() == null || decision.include();
        if (!include) {
            notices.add(SyncNotice.info(EXCLUDED_BY_ADMIN, null));
        }
        if (match.byAdmin) {
            notices.add(SyncNotice.info("MATCHED_BY_ADMIN", null));
        }
        if (match.target != null) {
            WebBook target = match.target;
            boolean rename = section.kind() == SectionKind.BOOK && section.title() != null
                    && !section.title().strip().equals(target.title())
                    && !SyncText.normalize(section.title()).equals(SyncText.normalize(target.title()));
            if (section.kind() != SectionKind.BOOK && section.title() != null
                    && !SyncText.normalize(section.title()).equals(SyncText.normalize(target.title()))) {
                notices.add(SyncNotice.info("SPECIAL_BOOK_TITLE_KEPT", section.title()));
            }
            ItemStatus status = rename ? ItemStatus.MODIFIED : ItemStatus.UNCHANGED;
            SyncChanges changes = new SyncChanges(target.title(), rename ? title : target.title(), null, null, 0, 0,
                    false, 0, 0, 0);
            return new SyncItem(section.key(), ItemKind.BOOK, status, null, title, section.number(), target.id(),
                    target.title(), null, null, target.updatedAt(), null, match.candidates,
                    rename && include && !hasError(notices), false, changes, notices);
        }
        if (match.conflict) {
            notices.add(SyncNotice.warning("BOOK_AMBIGUOUS", null));
            return new SyncItem(section.key(), ItemKind.BOOK, ItemStatus.CONFLICT, null, title, section.number(),
                    null, null, null, null, null, null, match.candidates, false, false, null, notices);
        }
        if (match.forcedNew) {
            notices.add(SyncNotice.info("CREATED_BY_ADMIN", null));
        }
        if (section.kind() != SectionKind.BOOK && webBooks.values().stream()
                .anyMatch(b -> b.kind() == section.kind().bookKind())) {
            notices.add(SyncNotice.error("SPECIAL_BOOK_EXISTS", null));
        }
        if (title.length() > StoryText.MAX_TITLE) {
            title = title.substring(0, StoryText.MAX_TITLE).strip();
        }
        SyncChanges changes = new SyncChanges(null, title, null, SyncText.slugify(title, StoryText.MAX_SLUG), 0, 0,
                false, 0, 0, 0);
        return new SyncItem(section.key(), ItemKind.BOOK, ItemStatus.NEW, null, title, section.number(), null, null,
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
        ChapterResult result = new ChapterResult();
        WebBook book = match.target;
        List<WebChapter> pool = book == null ? List.of() : book.chapters();
        List<WebChapter> elsewhere = web.stream().filter(b -> book == null || !b.id().equals(book.id()))
                .flatMap(b -> b.chapters().stream()).toList();
        Map<String, WebChapter> assigned = new HashMap<>();
        Map<String, String> adminChoice = new HashMap<>();
        Set<UUID> taken = new HashSet<>();
        Map<String, List<SyncNotice>> extra = new HashMap<>();
        Map<String, List<MatchCandidate>> candidates = new HashMap<>();
        Set<String> conflicts = new HashSet<>();

        // 1) Decisiones del administrador (solo con el libro ya emparejado: mover capitulos entre libros es
        //    reorganizar, que no esta en esta version).
        for (DocChapter chapter : section.chapters()) {
            SyncDecision decision = decisions.get(chapter.key());
            if (decision == null || decision.matchTo() == null || book == null) {
                continue;
            }
            if (SyncDecision.NEW.equals(decision.matchTo())) {
                adminChoice.put(chapter.key(), SyncDecision.NEW);
                continue;
            }
            UUID id = UUID.fromString(decision.matchTo());
            Optional<WebChapter> target = pool.stream().filter(c -> c.id().equals(id)).findFirst();
            if (target.isPresent() && taken.add(id)) {
                assigned.put(chapter.key(), target.get());
                adminChoice.put(chapter.key(), id.toString());
            }
        }

        // 2) Puntuaciones de todos los pares del libro.
        List<Pair> pairs = new ArrayList<>();
        for (DocChapter chapter : section.chapters()) {
            for (WebChapter candidate : pool) {
                pairs.add(pair(chapter, candidate, true));
            }
        }

        // 3) Identificador persistente del documento.
        for (DocChapter chapter : section.chapters()) {
            if (chapter.anchor() == null || adminChoice.containsKey(chapter.key())) {
                continue;
            }
            UUID id = UUID.fromString(chapter.anchor().substring(3));
            WebChapter target = webChapters.get(id);
            if (target == null) {
                extra.computeIfAbsent(chapter.key(), k -> new ArrayList<>())
                        .add(SyncNotice.warning("ANCHOR_UNKNOWN", chapter.anchor()));
            } else if (book != null && target.bookId().equals(book.id()) && taken.add(id)) {
                assigned.put(chapter.key(), target);
                extra.computeIfAbsent(chapter.key(), k -> new ArrayList<>())
                        .add(SyncNotice.info("MATCHED_BY_ANCHOR", null));
            } else {
                conflicts.add(chapter.key());
                candidates.put(chapter.key(), List.of(candidate(pair(chapter, target), "OTHER_BOOK")));
            }
        }

        // 4) Emparejamientos seguros, del mas fuerte al mas debil, cada uno una sola vez.
        if (book != null) {
            List<Pair> sure = pairs.stream().filter(this::isSure)
                    .filter(p -> hasMargin(p, pairs))
                    .sorted(Comparator.comparingDouble(Pair::score).reversed()).toList();
            for (Pair p : sure) {
                if (!assigned.containsKey(p.doc().key()) && !conflicts.contains(p.doc().key())
                        && !adminChoice.containsKey(p.doc().key()) && taken.add(p.web().id())) {
                    assigned.put(p.doc().key(), p.web());
                }
            }
        }

        // 5) Divisiones y fusiones: todos los implicados quedan en conflicto (salvo decision del administrador).
        for (WebChapter target : pool) {
            List<DocChapter> parts = section.chapters().stream()
                    .filter(c -> !adminChoice.containsKey(c.key()) && c.words() >= t.minWordsForContent())
                    .filter(c -> c.fingerprint().containedIn(target.fingerprint()) >= t.splitContainment())
                    .toList();
            if (parts.size() >= 2) {
                for (DocChapter part : parts) {
                    unassign(part.key(), assigned, taken);
                    conflicts.add(part.key());
                    extra.computeIfAbsent(part.key(), k -> new ArrayList<>())
                            .add(SyncNotice.warning("POSSIBLE_SPLIT", target.title()));
                }
            }
        }
        for (DocChapter chapter : section.chapters()) {
            if (adminChoice.containsKey(chapter.key()) || chapter.words() < t.minWordsForContent()) {
                continue;
            }
            List<WebChapter> merged = pool.stream().filter(w -> w.words() >= t.minWordsForContent())
                    .filter(w -> w.fingerprint().containedIn(chapter.fingerprint()) >= t.splitContainment())
                    .toList();
            if (merged.size() >= 2) {
                unassign(chapter.key(), assigned, taken);
                conflicts.add(chapter.key());
                extra.computeIfAbsent(chapter.key(), k -> new ArrayList<>()).add(SyncNotice.warning(
                        "POSSIBLE_MERGE", String.join(", ", merged.stream().map(WebChapter::title).toList())));
            }
        }

        // 6) Lo que queda: con un candidato razonable es conflicto; sin ninguno, nuevo.
        for (DocChapter chapter : section.chapters()) {
            if (assigned.containsKey(chapter.key()) && !conflicts.contains(chapter.key())) {
                continue;
            }
            List<MatchCandidate> list = new ArrayList<>(candidates.getOrDefault(chapter.key(), List.of()));
            for (Pair p : pairs) {
                if (p.doc() == chapter && isReasonable(p)) {
                    list.add(candidate(p, reasonOf(p)));
                }
            }
            for (WebChapter other : elsewhere) {
                Pair p = pair(chapter, other);
                if (p.reliable() && p.content() >= t.matchContent()) {
                    list.add(candidate(p, "OTHER_BOOK"));
                }
            }
            list.sort(Comparator.comparingDouble(MatchCandidate::score).reversed());
            candidates.put(chapter.key(), dedupe(list));
            if (!list.isEmpty()) {
                conflicts.add(chapter.key());
            }
        }

        // 7) Elementos.
        int lastMatchedNumber = 0;
        for (DocChapter chapter : section.chapters()) {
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
            WebChapter target = assigned.get(chapter.key());
            if (bookItem.status() == ItemStatus.CONFLICT) {
                notices.add(SyncNotice.warning("BOOK_UNRESOLVED", null));
                result.items.add(chapterItem(chapter, section, ItemStatus.CONFLICT, null, false, false,
                        chapterCandidates, notices));
                continue;
            }
            if (choice != null && !SyncDecision.NEW.equals(choice)) {
                notices.add(SyncNotice.info("MATCHED_BY_ADMIN", null));
            } else if (SyncDecision.NEW.equals(choice)) {
                if (!chapterCandidates.isEmpty()) {
                    notices.add(SyncNotice.warning("CREATED_DESPITE_CANDIDATES", null));
                } else {
                    notices.add(SyncNotice.info("CREATED_BY_ADMIN", null));
                }
                target = null;
            } else if (conflicts.contains(chapter.key())) {
                result.items.add(chapterItem(chapter, section, ItemStatus.CONFLICT, null, false, false,
                        chapterCandidates, notices));
                continue;
            }
            if (target != null) {
                result.matched.add(target.id());
                if (target.number() < lastMatchedNumber) {
                    result.orderDiffers = true;
                }
                lastMatchedNumber = Math.max(lastMatchedNumber, target.number());
                result.items.add(matchedItem(chapter, section, target, include, updateSlug, chapterCandidates,
                        notices));
            } else {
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
                result.items.add(chapterItem(chapter, section, ItemStatus.NEW, null,
                        include && parentOk && !hasError(notices), false, chapterCandidates, notices));
            }
        }
        return result;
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

    private static SyncItem chapterItem(DocChapter chapter, DocBook section, ItemStatus status, WebChapter target,
                                        boolean include, boolean updateSlug, List<MatchCandidate> candidates,
                                        List<SyncNotice> notices) {
        SyncChanges changes = status == ItemStatus.NEW ? new SyncChanges(null, chapter.title(), null,
                SyncText.slugify(chapter.title(), StoryText.MAX_SLUG), 0, chapter.words(), true, 0,
                chapter.images().size(), 0) : null;
        return new SyncItem(chapter.key(), ItemKind.CHAPTER, status, section.key(), chapter.title(),
                chapter.ordinal(), target == null ? null : target.id(), null, null, null, null, null, candidates,
                include, updateSlug, changes, notices);
    }

    private Pair pair(DocChapter doc, WebChapter web) {
        return pair(doc, web, false);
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
        double score = reliable ? combined(content, title, number)
                : (t.titleWeight() * title + t.numberWeight() * (number ? 1 : 0))
                / Math.max(1e-9, t.titleWeight() + t.numberWeight());
        return new Pair(doc, web, content, overlap, title, number, score, reliable);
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

    private boolean isReasonable(Pair p) {
        return (p.reliable() && (p.content() >= t.candidateContent() || p.overlap() >= t.candidateContent()))
                || p.title() >= t.candidateTitle();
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
