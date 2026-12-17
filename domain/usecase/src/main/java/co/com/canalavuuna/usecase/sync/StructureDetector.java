package co.com.canalavuuna.usecase.sync;

import co.com.canalavuuna.model.sync.BlockType;
import co.com.canalavuuna.model.sync.DetectedChapter;
import co.com.canalavuuna.model.sync.DetectedOutline;
import co.com.canalavuuna.model.sync.DetectedSection;
import co.com.canalavuuna.model.sync.DetectionSettings;
import co.com.canalavuuna.model.sync.HeadingCandidate;
import co.com.canalavuuna.model.sync.ManuscriptBlock;
import co.com.canalavuuna.model.sync.NoticeLevel;
import co.com.canalavuuna.model.sync.SectionKind;
import co.com.canalavuuna.model.sync.StructureOverride;
import co.com.canalavuuna.model.sync.StructureRole;
import co.com.canalavuuna.model.sync.SyncNotice;
import co.com.canalavuuna.model.sync.exceptions.SyncException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Detecta prologo, libros, capitulos y epilogo en el manuscrito. Nunca decide por una sola señal: combina el texto
 * ("Capitulo 3 — Titulo"), el estilo o nivel de esquema, el salto de pagina, el formato (negrita, centrado, tamaño) y la
 * coherencia con el resto del documento (el "patron dominante" con el que este documento marca sus capitulos y la
 * numeracion). Lo que no llega a la puntuacion queda como dudoso para que lo confirme el administrador; los titulos de
 * escena o subtitulos que no siguen el patron se quedan como texto del capitulo.
 *
 * <p>Recorre el documento dos veces (nunca lo carga entero): la primera para conocer los encabezados y la segunda para
 * repartir el texto entre los capitulos, que entrega uno a uno a {@link ChapterSink}.
 */
public final class StructureDetector {

    /** Fuente de bloques que se puede recorrer varias veces, en orden. */
    public interface BlockSource {
        void forEach(Consumer<ManuscriptBlock> consumer);
    }

    /** Recibe cada capitulo detectado con los bloques de su texto (sin el encabezado). */
    public interface ChapterSink {
        void chapter(String sectionKey, DetectedChapter chapter, List<ManuscriptBlock> blocks);
    }

    private static final Pattern CHAPTER = Pattern.compile("^(cap[ií]tulo|chapter|cap\\.)\\s+(.+)$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern BOOK = Pattern.compile("^(libro|book)\\s+(.+)$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern PROLOGUE = Pattern.compile("^(pr[oó]logo|prologue)(?:\\s*[.:\\-–—|]+\\s*|\\s+|$)(.*)$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern EPILOGUE = Pattern.compile("^(ep[ií]logo|epilogue)(?:\\s*[.:\\-–—|]+\\s*|\\s+|$)(.*)$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern SEPARATOR = Pattern.compile("\\s*(?:[.:|–—]|\\s-\\s)\\s*");
    private static final Pattern HEADING_STYLE = Pattern.compile(
            "(heading|t[ií]tulo|title|encabezado|cap[ií]tulo|chapter)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern TOC_STYLE = Pattern.compile(
            "^(toc|tdc|[ií]ndice|contenido|table of contents|tabla de contenido)", Pattern.CASE_INSENSITIVE
                    | Pattern.UNICODE_CASE);
    private static final Pattern TOC_LINE = Pattern.compile("(\\.{3,}|…{2,}|\\t|\\s{3,})\\s*\\d{1,4}\\s*$");
    private static final Pattern SENTENCE_END = Pattern.compile("[.?!…»\"”]\\s*$");
    private static final Pattern TOC_STYLE_ID = Pattern.compile("^(toc|tdc)\\d*$", Pattern.CASE_INSENSITIVE);
    private static final int BODY_AFTER_FIRST_CHAPTER = 50;
    private static final int PLAIN_TITLE_LENGTH = 80;
    private static final int PLAIN_TITLE_WORDS = 10;
    private static final Pattern PLAIN_TITLE_END = Pattern.compile("[,;:\\-–—]\\s*$");
    private static final double LARGER_TEXT = 1.15;
    private static final double SURE_MARGIN = 0.15;
    private static final double DOMINANT_BONUS = 0.1;

    private enum Kind { PROLOGUE, EPILOGUE, BOOK, CHAPTER }

    /** Un parrafo que podria ser un encabezado. */
    private static final class Line {
        final int seq;
        final String text;
        final Kind kind;
        final Integer number;
        final String title;
        final boolean headingish;
        final boolean formatted;
        final boolean pageBreak;
        final String signature;
        final String anchor;
        int bodyWordsBefore;
        int bodyWordsAfter;
        Line next;
        double score;
        boolean toc;

        Line(int seq, String text, Kind kind, Integer number, String title, boolean headingish, boolean formatted,
             boolean pageBreak, Integer outline, String anchor) {
            this.seq = seq;
            this.text = text;
            this.kind = kind;
            this.number = number;
            this.title = title;
            this.headingish = headingish;
            this.formatted = formatted;
            this.pageBreak = pageBreak;
            this.signature = headingish + "|" + outline + "|" + formatted + "|" + pageBreak;
            this.anchor = anchor;
        }
    }

    /** Un encabezado aceptado. */
    private record Heading(Kind kind, Integer number, String title, Integer subtitleSeq, String anchor,
                           double confidence, List<SyncNotice> notices) {
    }

    private final DetectionSettings settings;

    public StructureDetector(DetectionSettings settings) {
        this.settings = settings;
    }

    public DetectedOutline detect(BlockSource source, List<StructureOverride> overrides, int maxChapters,
                                  ChapterSink sink) {
        Map<Integer, StructureRole> forced = new HashMap<>();
        overrides.forEach(o -> forced.put(o.seq(), o.role()));
        Scan scan = scan(source, forced);
        List<HeadingCandidate> doubtful = new ArrayList<>();
        List<SyncNotice> notices = new ArrayList<>();
        Map<Integer, Heading> headings = decide(scan, forced, doubtful, notices);
        return split(source, scan, headings, doubtful, notices, maxChapters, sink);
    }

    // ---------------------------------------------------------------------------------------------- primera pasada

    private static final class Scan {
        final List<Line> lines = new ArrayList<>();
        /** Parrafos cortos (posibles subtitulos), por bloque. */
        final Map<Integer, Line> shortLines = new HashMap<>();
        final Set<Integer> tocBlocks = new HashSet<>();
        String dominant;
    }

    private Scan scan(BlockSource source, Map<Integer, StructureRole> forced) {
        Scan scan = new Scan();
        boolean[] afterBreak = {true};
        int[] bodyWords = {0};
        Line[] previous = {null};
        Line[] waitingNext = {null};
        source.forEach(block -> {
            if (block.type() == BlockType.PAGE_BREAK) {
                afterBreak[0] = true;
                return;
            }
            if (!block.isTextual()) {
                return;
            }
            String text = block.text().strip();
            if (text.isEmpty()) {
                return;
            }
            if (isToc(block, text)) {
                scan.tocBlocks.add(block.seq());
                return;
            }
            Line line = text.length() <= settings.maxHeadingLength() && block.type() == BlockType.PARAGRAPH
                    ? classify(block, text, afterBreak[0]) : null;
            if (waitingNext[0] != null) {
                waitingNext[0].next = line != null ? line : new Line(block.seq(), text.length() > 200
                        ? text.substring(0, 200) : text, null, null, null, false, false, false, null, null);
                waitingNext[0] = null;
            }
            if (line != null) {
                scan.shortLines.put(line.seq, line);
            }
            boolean candidate = line != null && (line.kind != null || forced.containsKey(line.seq)
                    || line.headingish);
            if (candidate) {
                scan.lines.add(line);
                waitingNext[0] = line;
                // El texto entre encabezados con patron sirve para reconocer un indice (no tiene texto entre ellos).
                if (line.kind != null) {
                    line.bodyWordsBefore = bodyWords[0];
                    if (previous[0] != null) {
                        previous[0].bodyWordsAfter = bodyWords[0];
                    }
                    previous[0] = line;
                    bodyWords[0] = 0;
                }
            } else {
                bodyWords[0] += SyncText.countWords(text);
            }
            afterBreak[0] = false;
        });
        if (previous[0] != null) {
            previous[0].bodyWordsAfter = bodyWords[0];
        }
        markTableOfContents(scan);
        scoreLines(scan);
        return scan;
    }

    private Line classify(ManuscriptBlock block, String text, boolean afterBreak) {
        boolean headingish = block.outlineLevel() != null || matches(HEADING_STYLE, block.styleName())
                || matches(HEADING_STYLE, block.styleId());
        boolean formatted = block.allBold() || "center".equals(block.align())
                || (block.relativeSize() != null && block.relativeSize() >= LARGER_TEXT);
        boolean pageBreak = afterBreak || block.pageBreakBefore();
        Kind kind = null;
        Integer number = null;
        String title = null;
        Matcher m;
        if ((m = PROLOGUE.matcher(text)).matches()) {
            kind = Kind.PROLOGUE;
            title = blankToNull(m.group(2));
        } else if ((m = EPILOGUE.matcher(text)).matches()) {
            kind = Kind.EPILOGUE;
            title = blankToNull(m.group(2));
        } else if ((m = CHAPTER.matcher(text)).matches() || (m = BOOK.matcher(text)).matches()) {
            String[] parsed = splitNumber(m.group(2));
            if (parsed != null) {
                kind = m.pattern() == CHAPTER ? Kind.CHAPTER : Kind.BOOK;
                number = Integer.parseInt(parsed[0]);
                title = blankToNull(parsed[1]);
            }
        }
        return new Line(block.seq(), text, kind, number, title, headingish, formatted, pageBreak,
                block.outlineLevel(), block.anchor());
    }

    /** "3 — La caida" -> [3, "La caida"]; "treinta y dos" -> [32, null]; null si no empieza por un numero. */
    static String[] splitNumber(String rest) {
        String value = rest.strip();
        Matcher sep = SEPARATOR.matcher(value);
        if (sep.find() && sep.start() > 0) {
            Integer number = SyncText.parseNumber(value.substring(0, sep.start()));
            if (number != null) {
                return new String[] {String.valueOf(number), value.substring(sep.end()).strip()};
            }
        }
        String[] tokens = value.split("\\s+");
        for (int take = Math.min(3, tokens.length); take >= 1; take--) {
            Integer number = SyncText.parseNumber(String.join(" ", java.util.Arrays.copyOfRange(tokens, 0, take)));
            if (number != null) {
                String title = String.join(" ", java.util.Arrays.copyOfRange(tokens, take, tokens.length));
                return new String[] {String.valueOf(number), stripLeadingSeparators(title)};
            }
        }
        return null;
    }

    private static String stripLeadingSeparators(String title) {
        return title.replaceFirst("^[\\s.:|–—-]+", "").strip();
    }

    private static boolean isToc(ManuscriptBlock block, String text) {
        return matches(TOC_STYLE, block.styleName()) || (block.styleId() != null
                && TOC_STYLE_ID.matcher(block.styleId()).matches()) || TOC_LINE.matcher(text).find();
    }

    /**
     * Un indice al principio del documento: varios encabezados seguidos sin texto entre ellos, antes del primer
     * capitulo con texto. Mas adelante, encabezados vacios seguidos son capitulos vacios (se avisa, no se omiten).
     */
    private void markTableOfContents(Scan scan) {
        List<Line> patterned = scan.lines.stream().filter(l -> l.kind != null).toList();
        int run = 0;
        for (int i = 0; i < patterned.size(); i++) {
            Line line = patterned.get(i);
            if (line.kind == Kind.CHAPTER && line.bodyWordsAfter >= BODY_AFTER_FIRST_CHAPTER) {
                break;
            }
            boolean continues = i > 0 && line.bodyWordsBefore == 0;
            run = continues ? run + 1 : 1;
            if (run >= settings.tocRun()) {
                for (int j = i - run + 1; j <= i; j++) {
                    patterned.get(j).toc = true;
                }
            }
        }
    }

    private void scoreLines(Scan scan) {
        Map<String, Integer> signatures = new HashMap<>();
        for (Line line : scan.lines) {
            line.score = baseScore(line);
            if (line.kind == Kind.CHAPTER && !line.toc && line.score >= settings.acceptScore()) {
                signatures.merge(line.signature, 1, Integer::sum);
            }
        }
        scan.dominant = signatures.entrySet().stream().filter(e -> e.getValue() >= 2)
                .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
        // Un documento sin formato en sus capitulos: el patron dominante es el de los que solo tienen el texto.
        if (scan.dominant == null) {
            Map<String, Integer> plain = new HashMap<>();
            scan.lines.stream().filter(l -> l.kind == Kind.CHAPTER && !l.toc)
                    .forEach(l -> plain.merge(l.signature, 1, Integer::sum));
            scan.dominant = plain.entrySet().stream().filter(e -> e.getValue() >= 3)
                    .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
        }
        for (Line line : scan.lines) {
            if (line.kind != null && line.signature.equals(scan.dominant)) {
                line.score = Math.min(1, line.score + DOMINANT_BONUS + (line.headingish || line.formatted
                        || line.pageBreak ? 0 : DOMINANT_BONUS));
            }
        }
    }

    private double baseScore(Line line) {
        if (line.kind == null) {
            return 0;
        }
        double score = 0.45;
        if (line.headingish) {
            score += 0.3;
        }
        if (line.pageBreak) {
            score += 0.15;
        }
        if (line.formatted) {
            score += 0.15;
        }
        if (line.text.length() <= 80) {
            score += 0.05;
        }
        return Math.min(1, score);
    }

    // ---------------------------------------------------------------------------------------------- decision

    private Map<Integer, Heading> decide(Scan scan, Map<Integer, StructureRole> forced, List<HeadingCandidate> doubtful,
                                         List<SyncNotice> notices) {
        Map<Integer, Heading> accepted = new HashMap<>();
        Integer expectedBook = null;
        Integer expectedChapter = null;
        boolean prologue = false;
        boolean epilogue = false;
        int tocCount = scan.tocBlocks.size();
        for (Line line : scan.lines) {
            StructureRole role = forced.get(line.seq);
            if (line.toc && role == null) {
                tocCount++;
                continue;
            }
            if (role == StructureRole.TEXT) {
                continue;
            }
            if (line.kind == null) {
                if (role == StructureRole.CHAPTER) {
                    int number = expectedChapter == null ? 1 : expectedChapter;
                    accepted.put(line.seq, new Heading(Kind.CHAPTER, number, line.text, null, line.anchor, 1,
                            List.of(SyncNotice.info("MARKED_BY_ADMIN", null))));
                    expectedChapter = number + 1;
                } else if (line.headingish && scan.dominant != null && line.pageBreak
                        && line.signature.equals(scan.dominant)
                        && (line.next == null || line.next.kind == null)) {
                    // Seguido de otro encabezado (titulo del documento, de una parte) no puede ser un capitulo.
                    doubtful.add(new HeadingCandidate(line.seq, line.text, StructureRole.TEXT,
                            "HEADING_WITHOUT_NUMBER", 0.5));
                }
                continue;
            }
            boolean sure = role == StructureRole.CHAPTER || line.score >= settings.acceptScore();
            List<SyncNotice> lineNotices = new ArrayList<>();
            switch (line.kind) {
                case PROLOGUE, EPILOGUE -> {
                    boolean isPrologue = line.kind == Kind.PROLOGUE;
                    if (!sure) {
                        addDoubtful(doubtful, line, "WEAK_SIGNALS");
                        continue;
                    }
                    if (isPrologue ? prologue : epilogue) {
                        notices.add(SyncNotice.error(isPrologue ? "DUPLICATE_PROLOGUE" : "DUPLICATE_EPILOGUE",
                                line.text, line.seq));
                        doubtful.add(new HeadingCandidate(line.seq, line.text, StructureRole.TEXT,
                                "DUPLICATE_SECTION", line.score));
                        continue;
                    }
                    if (isPrologue) {
                        prologue = true;
                    } else {
                        epilogue = true;
                    }
                    expectedChapter = 1;
                }
                case BOOK -> {
                    if (!sure) {
                        addDoubtful(doubtful, line, "WEAK_SIGNALS");
                        continue;
                    }
                    if (expectedBook != null && !expectedBook.equals(line.number)) {
                        lineNotices.add(SyncNotice.warning("BOOK_NUMBERING", "expected " + expectedBook, line.seq));
                    }
                    expectedBook = line.number + 1;
                    expectedChapter = 1;
                }
                case CHAPTER -> {
                    boolean fits = expectedChapter == null || expectedChapter.equals(line.number);
                    if (role != StructureRole.CHAPTER) {
                        if (!sure) {
                            if (line.score >= settings.doubtfulScore()) {
                                addDoubtful(doubtful, line, "WEAK_SIGNALS");
                            }
                            continue;
                        }
                        if (!fits && line.score < settings.acceptScore() + SURE_MARGIN) {
                            addDoubtful(doubtful, line, "NUMBER_OUT_OF_SEQUENCE");
                            continue;
                        }
                    }
                    if (!fits) {
                        lineNotices.add(SyncNotice.warning(line.number < expectedChapter ? "CHAPTER_NUMBER_REPEATED"
                                : "CHAPTER_NUMBERING", "expected " + expectedChapter, line.seq));
                    }
                    expectedChapter = line.number + 1;
                }
            }
            Integer subtitle = null;
            String title = line.title;
            if (title == null && line.next != null && isSubtitle(line.next)) {
                subtitle = line.next.seq;
                title = line.next.text;
            } else if (title == null && line.next != null && looksLikePlainTitle(line.next)) {
                // Sin estilos (o en un PDF) el titulo no destaca: se toma por su forma y se avisa para revisarlo.
                subtitle = line.next.seq;
                title = line.next.text;
                lineNotices.add(new SyncNotice("TITLE_FROM_NEXT_LINE", NoticeLevel.INFO, title, line.next.seq));
            }
            if (role == StructureRole.CHAPTER && line.kind != Kind.CHAPTER) {
                lineNotices.add(SyncNotice.info("MARKED_BY_ADMIN", null));
            }
            String anchor = line.anchor != null ? line.anchor
                    : subtitle != null && scan.shortLines.containsKey(subtitle) ? scan.shortLines.get(subtitle).anchor
                    : null;
            accepted.put(line.seq, new Heading(line.kind, line.number, title, subtitle, anchor, line.score,
                    lineNotices));
        }
        if (tocCount > 0) {
            notices.add(SyncNotice.info("TABLE_OF_CONTENTS_SKIPPED", String.valueOf(tocCount)));
        }
        return accepted;
    }

    private static void addDoubtful(List<HeadingCandidate> doubtful, Line line, String reason) {
        doubtful.add(new HeadingCandidate(line.seq, line.text, StructureRole.TEXT, reason, line.score));
    }

    /** La linea siguiente a "Capitulo 3" es su titulo si es corta, no es otro encabezado y destaca como titulo. */
    private boolean isSubtitle(Line next) {
        return next.kind == null && next.text.length() <= settings.maxHeadingLength()
                && (next.headingish || next.formatted || !SENTENCE_END.matcher(next.text).find() && next.pageBreak);
    }

    /**
     * Una linea corta sin forma de oracion: empieza con mayuscula, sin puntuacion final ni raya de dialogo, y con pocas
     * palabras ("El eco de una promesa").
     */
    private static boolean looksLikePlainTitle(Line next) {
        String text = next.text.strip();
        if (next.kind != null || text.isEmpty() || text.length() > PLAIN_TITLE_LENGTH
                || !Character.isUpperCase(text.codePointAt(0)) || SENTENCE_END.matcher(text).find()
                || PLAIN_TITLE_END.matcher(text).find()) {
            return false;
        }
        return text.split("\\s+").length <= PLAIN_TITLE_WORDS;
    }

    // ---------------------------------------------------------------------------------------------- segunda pasada

    private DetectedOutline split(BlockSource source, Scan scan, Map<Integer, Heading> headings,
                                  List<HeadingCandidate> doubtful, List<SyncNotice> notices, int maxChapters,
                                  ChapterSink sink) {
        Splitter splitter = new Splitter(scan, headings, maxChapters, sink);
        source.forEach(splitter::accept);
        splitter.finish();
        notices.addAll(splitter.notices);
        return new DetectedOutline(splitter.sections, doubtful, notices);
    }

    private final class Splitter {
        final Scan scan;
        final Map<Integer, Heading> headings;
        final Set<Integer> subtitles = new HashSet<>();
        final int maxChapters;
        final ChapterSink sink;
        final List<DetectedSection> sections = new ArrayList<>();
        final List<SyncNotice> notices = new ArrayList<>();
        // Seccion en curso
        String sectionKey;
        SectionKind sectionKind;
        Integer sectionNumber;
        String sectionTitle;
        int sectionSeq;
        List<DetectedChapter> sectionChapters = new ArrayList<>();
        List<SyncNotice> sectionNotices = new ArrayList<>();
        int outsideWords;
        int outsideImages;
        // Capitulo en curso
        Heading chapter;
        Integer chapterSeq;
        List<ManuscriptBlock> chapterBlocks = new ArrayList<>();
        boolean implicitChapter;
        int frontWords;
        int chapterCounter;
        int sectionCounter;

        Splitter(Scan scan, Map<Integer, Heading> headings, int maxChapters, ChapterSink sink) {
            this.scan = scan;
            this.headings = headings;
            this.maxChapters = maxChapters;
            this.sink = sink;
            headings.values().stream().filter(h -> h.subtitleSeq() != null).forEach(h -> subtitles.add(h.subtitleSeq()));
        }

        void accept(ManuscriptBlock block) {
            Heading heading = headings.get(block.seq());
            if (heading != null) {
                switch (heading.kind()) {
                    case PROLOGUE -> startSection(SectionKind.PROLOGUE, null, heading, block.seq());
                    case EPILOGUE -> startSection(SectionKind.EPILOGUE, null, heading, block.seq());
                    case BOOK -> startSection(SectionKind.BOOK, heading.number(), heading, block.seq());
                    case CHAPTER -> startChapter(heading, block.seq());
                }
                return;
            }
            if (subtitles.contains(block.seq()) || scan.tocBlocks.contains(block.seq())
                    || isTocLine(block.seq())) {
                return;
            }
            if (chapter != null || implicitChapter) {
                chapterBlocks.add(block);
                return;
            }
            int words = block.isTextual() ? SyncText.countWords(block.text()) : 0;
            if (sectionKey == null) {
                frontWords += words;
            } else if (sectionKind != SectionKind.BOOK) {
                // Prologo o epilogo sin capitulos: su texto es un capitulo implicito.
                implicitChapter = true;
                chapterSeq = null;
                chapterBlocks.add(block);
            } else {
                outsideWords += words;
                if (block.type() == BlockType.IMAGE) {
                    outsideImages++;
                }
            }
        }

        private boolean isTocLine(int seq) {
            Line line = scan.shortLines.get(seq);
            return line != null && line.toc;
        }

        void startSection(SectionKind kind, Integer number, Heading heading, int seq) {
            closeSection();
            sectionKey = "s" + (++sectionCounter);
            sectionKind = kind;
            sectionNumber = number;
            sectionTitle = heading.title();
            sectionSeq = seq;
            sectionNotices = new ArrayList<>(heading.notices());
        }

        void startChapter(Heading heading, int seq) {
            closeChapter();
            if (sectionKey == null) {
                sectionKey = "s" + (++sectionCounter);
                sectionKind = SectionKind.BOOK;
                sectionNumber = 1;
                sectionSeq = seq;
                sectionNotices = new ArrayList<>();
                notices.add(SyncNotice.warning("NO_BOOK_HEADINGS", null));
            }
            chapter = heading;
            chapterSeq = seq;
        }

        void closeChapter() {
            if (chapter == null && !implicitChapter) {
                return;
            }
            if (chapterCounter >= maxChapters) {
                throw SyncException.limitExceeded("the document has more than " + maxChapters + " chapters");
            }
            int ordinal = sectionChapters.size() + 1;
            List<SyncNotice> chapterNotices = new ArrayList<>();
            String title;
            Integer declared;
            String anchor;
            double confidence;
            if (implicitChapter) {
                declared = null;
                anchor = null;
                confidence = 1;
                title = sectionTitle != null ? sectionTitle : sectionKind == SectionKind.PROLOGUE ? "Prólogo"
                        : "Epílogo";
            } else {
                declared = chapter.number();
                anchor = chapter.anchor();
                confidence = chapter.confidence();
                chapterNotices.addAll(chapter.notices());
                if (chapter.title() != null) {
                    title = chapter.title();
                } else {
                    title = "Capítulo " + declared;
                    chapterNotices.add(SyncNotice.info("TITLE_MISSING", null));
                }
            }
            if (title.length() > co.com.canalavuuna.model.story.StoryText.MAX_TITLE) {
                title = title.substring(0, co.com.canalavuuna.model.story.StoryText.MAX_TITLE).strip();
                chapterNotices.add(SyncNotice.warning("TITLE_TRUNCATED", null));
            }
            int from = chapterBlocks.isEmpty() ? (chapterSeq == null ? 0 : chapterSeq + 1)
                    : chapterBlocks.getFirst().seq();
            int to = chapterBlocks.isEmpty() ? from - 1 : chapterBlocks.getLast().seq();
            DetectedChapter detected = new DetectedChapter("c" + (++chapterCounter), ordinal, declared, title,
                    chapterSeq, from, to, anchor, confidence, chapterNotices);
            sectionChapters.add(detected);
            sink.chapter(sectionKey, detected, List.copyOf(chapterBlocks));
            chapter = null;
            chapterSeq = null;
            implicitChapter = false;
            chapterBlocks = new ArrayList<>();
        }

        void closeSection() {
            closeChapter();
            if (sectionKey == null) {
                return;
            }
            if (outsideWords > 0) {
                sectionNotices.add(SyncNotice.warning("TEXT_OUTSIDE_CHAPTERS", String.valueOf(outsideWords)));
            }
            if (outsideImages > 0) {
                sectionNotices.add(SyncNotice.warning("IMAGES_OUTSIDE_CHAPTERS", String.valueOf(outsideImages)));
            }
            if (sectionChapters.isEmpty()) {
                sectionNotices.add(SyncNotice.warning("SECTION_WITHOUT_CHAPTERS", null));
            }
            sections.add(new DetectedSection(sectionKey, sectionKind, sectionNumber, sectionTitle, sectionSeq,
                    sectionChapters, sectionNotices));
            sectionKey = null;
            sectionChapters = new ArrayList<>();
            outsideWords = 0;
            outsideImages = 0;
        }

        void finish() {
            closeSection();
            if (frontWords > 0) {
                notices.add(SyncNotice.info("FRONT_MATTER_SKIPPED", String.valueOf(frontWords)));
            }
            if (sections.isEmpty()) {
                notices.add(SyncNotice.error("NO_STRUCTURE", null));
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- utilidades

    private static boolean matches(Pattern pattern, String value) {
        return value != null && pattern.matcher(value.toLowerCase(Locale.ROOT)).find();
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String stripped = stripLeadingSeparators(value);
        return stripped.isEmpty() ? null : stripped;
    }
}
