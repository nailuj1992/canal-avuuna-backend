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

    /**
     * Palabra que abre un encabezado, seguida de un separador, un espacio o el final. El resto de la linea se lee sin
     * expresiones regulares (sin riesgo de retroceso exponencial con textos largos).
     */
    private static final Pattern KEYWORD = Pattern.compile(
            "^(pr[oó]logo|prologue|ep[ií]logo|epilogue|cap[ií]tulo|chapter|cap\\.|libro|book)(?=[\\s.:|\\-–—]|$)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    /** Separadores entre el numero y el titulo ("3 — La caida", "3: La caida"); el guion solo entre espacios. */
    private static final String SEPARATORS = ".:|–—";
    private static final Pattern HEADING_STYLE = Pattern.compile(
            "(heading|t[ií]tulo|title|encabezado|cap[ií]tulo|chapter)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern TOC_STYLE = Pattern.compile(
            "^(toc|tdc|[ií]ndice|contenido|table of contents|tabla de contenido)", Pattern.CASE_INSENSITIVE
                    | Pattern.UNICODE_CASE);
    private static final Pattern SENTENCE_END = Pattern.compile("[.?!…»\"”]\\s*$");
    private static final Pattern TOC_STYLE_ID = Pattern.compile("^(toc|tdc)\\d*$", Pattern.CASE_INSENSITIVE);
    private static final int BODY_AFTER_FIRST_CHAPTER = 50;
    private static final int PLAIN_TITLE_LENGTH = 80;
    private static final int PLAIN_TITLE_WORDS = 10;
    private static final Pattern PLAIN_TITLE_END = Pattern.compile("[,;:\\-–—]\\s*$");
    private static final double LARGER_TEXT = 1.15;
    private static final double SURE_MARGIN = 0.15;
    private static final double DOMINANT_BONUS = 0.1;
    private static final String WEAK_SIGNALS = "WEAK_SIGNALS";
    private static final String MARKED_BY_ADMIN = "MARKED_BY_ADMIN";

    enum Kind { PROLOGUE, EPILOGUE, BOOK, CHAPTER }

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

        Line(ManuscriptBlock block, String text, Parsed parsed, boolean headingish, boolean formatted,
             boolean pageBreak) {
            this.seq = block.seq();
            this.text = text;
            this.kind = parsed == null ? null : parsed.kind();
            this.number = parsed == null ? null : parsed.number();
            this.title = parsed == null ? null : parsed.title();
            this.headingish = headingish;
            this.formatted = formatted;
            this.pageBreak = pageBreak;
            this.signature = headingish + "|" + block.outlineLevel() + "|" + formatted + "|" + pageBreak;
            this.anchor = block.anchor();
        }

        /** Una linea de texto normal (solo como posible titulo de la anterior). */
        Line(int seq, String text) {
            this.seq = seq;
            this.text = text;
            this.kind = null;
            this.number = null;
            this.title = null;
            this.headingish = false;
            this.formatted = false;
            this.pageBreak = false;
            this.signature = "false|null|false|false";
            this.anchor = null;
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
        Scanner scanner = new Scanner(forced);
        source.forEach(scanner::accept);
        Scan scan = scanner.finish();
        markTableOfContents(scan);
        scoreLines(scan);
        return scan;
    }

    /** Primera pasada: lineas cortas que podrian ser encabezados, con lo que las rodea. */
    private final class Scanner {
        final Scan scan = new Scan();
        final Map<Integer, StructureRole> forced;
        boolean afterBreak = true;
        int bodyWords;
        Line previous;
        Line waitingNext;

        Scanner(Map<Integer, StructureRole> forced) {
            this.forced = forced;
        }

        void accept(ManuscriptBlock block) {
            if (block.type() == BlockType.PAGE_BREAK) {
                afterBreak = true;
                return;
            }
            String text = block.isTextual() ? block.text().strip() : "";
            if (text.isEmpty()) {
                return;
            }
            if (isToc(block, text)) {
                scan.tocBlocks.add(block.seq());
                return;
            }
            Line line = text.length() <= settings.maxHeadingLength() && block.type() == BlockType.PARAGRAPH
                    ? classify(block, text, afterBreak) : null;
            linkNext(block, text, line);
            if (line != null && isCandidate(line)) {
                register(line);
            } else {
                bodyWords += SyncText.countWords(text);
            }
            afterBreak = false;
        }

        /** La linea que sigue a un posible encabezado (puede ser su titulo). */
        private void linkNext(ManuscriptBlock block, String text, Line line) {
            if (waitingNext != null) {
                String shortText = text.length() > 200 ? text.substring(0, 200) : text;
                waitingNext.next = line != null ? line : new Line(block.seq(), shortText);
                waitingNext = null;
            }
            if (line != null) {
                scan.shortLines.put(line.seq, line);
            }
        }

        private boolean isCandidate(Line line) {
            return line.kind != null || forced.containsKey(line.seq) || line.headingish;
        }

        private void register(Line line) {
            scan.lines.add(line);
            waitingNext = line;
            // El texto entre encabezados con patron sirve para reconocer un indice (no tiene texto entre ellos).
            if (line.kind != null) {
                line.bodyWordsBefore = bodyWords;
                if (previous != null) {
                    previous.bodyWordsAfter = bodyWords;
                }
                previous = line;
                bodyWords = 0;
            }
        }

        Scan finish() {
            if (previous != null) {
                previous.bodyWordsAfter = bodyWords;
            }
            return scan;
        }

        private Line classify(ManuscriptBlock block, String text, boolean afterBreak) {
            boolean headingish = block.outlineLevel() != null || matches(HEADING_STYLE, block.styleName())
                    || matches(HEADING_STYLE, block.styleId());
            boolean formatted = block.allBold() || "center".equals(block.align())
                    || (block.relativeSize() != null && block.relativeSize() >= LARGER_TEXT);
            boolean pageBreak = afterBreak || block.pageBreakBefore();
            Parsed parsed = parseHeading(text);
            return new Line(block, text, parsed, headingish, formatted, pageBreak);
        }
    }

    /** Lo que dice una linea con forma de encabezado. */
    record Parsed(Kind kind, Integer number, String title) {
    }

    /** "Capítulo 3 — La caida", "LIBRO II: El viaje", "Prólogo - El comienzo"; null si no tiene esa forma. */
    static Parsed parseHeading(String text) {
        Matcher m = KEYWORD.matcher(text);
        if (!m.find()) {
            return null;
        }
        Kind kind = keywordKind(m.group(1).toLowerCase(Locale.ROOT));
        String rest = text.substring(m.end());
        if (kind == Kind.PROLOGUE || kind == Kind.EPILOGUE) {
            return new Parsed(kind, null, blankToNull(rest));
        }
        // Capitulo y libro: un espacio y luego el numero.
        if (rest.isBlank() || !Character.isWhitespace(rest.charAt(0))) {
            return null;
        }
        String[] numbered = splitNumber(rest);
        return numbered.length == 0 ? null
                : new Parsed(kind, Integer.parseInt(numbered[0]), blankToNull(numbered[1]));
    }

    private static Kind keywordKind(String word) {
        if (word.startsWith("pr")) {
            return Kind.PROLOGUE;
        }
        if (word.startsWith("ep")) {
            return Kind.EPILOGUE;
        }
        return word.startsWith("li") || word.equals("book") ? Kind.BOOK : Kind.CHAPTER;
    }

    /** "3 — La caida" -> [3, "La caida"]; "treinta y dos" -> [32, ""]; vacio si no empieza por un numero. */
    static String[] splitNumber(String rest) {
        String value = rest.strip();
        int[] sep = findSeparator(value);
        if (sep.length > 0 && sep[0] > 0) {
            Integer number = SyncText.parseNumber(value.substring(0, sep[0]));
            if (number != null) {
                return new String[] {String.valueOf(number), value.substring(sep[1]).strip()};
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
        return new String[0];
    }

    /**
     * El primer separador de la linea con los espacios que lo rodean: [inicio, fin], o vacio. Un guion solo cuenta
     * entre espacios ("3 - La caida"), para no partir palabras compuestas.
     */
    static int[] findSeparator(String value) {
        int length = value.length();
        for (int i = 0; i < length; i++) {
            char c = value.charAt(i);
            boolean dash = c == '-' && i > 0 && i + 1 < length && Character.isWhitespace(value.charAt(i - 1))
                    && Character.isWhitespace(value.charAt(i + 1));
            if (dash || SEPARATORS.indexOf(c) >= 0) {
                int start = i;
                while (start > 0 && Character.isWhitespace(value.charAt(start - 1))) {
                    start--;
                }
                int end = i + 1;
                while (end < length && Character.isWhitespace(value.charAt(end))) {
                    end++;
                }
                return new int[] {start, end};
            }
        }
        return new int[0];
    }

    private static String stripLeadingSeparators(String title) {
        return title.replaceFirst("^[\\s.:|–—-]+", "").strip();
    }

    private static boolean isToc(ManuscriptBlock block, String text) {
        return matches(TOC_STYLE, block.styleName()) || (block.styleId() != null
                && TOC_STYLE_ID.matcher(block.styleId()).matches()) || looksLikeTocLine(text);
    }

    /**
     * Linea de indice: termina en un numero de pagina (1 a 4 cifras) precedido de puntos guia ("...", "……"), un
     * tabulador o varios espacios.
     */
    static boolean looksLikeTocLine(String text) {
        int end = text.length();
        while (end > 0 && Character.isWhitespace(text.charAt(end - 1))) {
            end--;
        }
        int digits = end;
        while (digits > 0 && isAsciiDigit(text.charAt(digits - 1))) {
            digits--;
        }
        if (end - digits < 1 || end - digits > 4) {
            return false;
        }
        int spaces = digits;
        boolean tab = false;
        while (spaces > 0 && Character.isWhitespace(text.charAt(spaces - 1))) {
            tab |= text.charAt(spaces - 1) == '\t';
            spaces--;
        }
        if (tab || digits - spaces >= 3) {
            return true;
        }
        return trailingRun(text, spaces, '.') >= 3 || trailingRun(text, spaces, '…') >= 2;
    }

    private static boolean isAsciiDigit(char c) {
        return c >= '0' && c <= '9';
    }

    /** Cuantas veces seguidas aparece {@code c} justo antes de {@code end}. */
    private static int trailingRun(String text, int end, char c) {
        int at = end;
        while (at > 0 && text.charAt(at - 1) == c) {
            at--;
        }
        return end - at;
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
        Decider decider = new Decider(scan, doubtful, notices);
        for (Line line : scan.lines) {
            decider.consider(line, forced.get(line.seq));
        }
        if (decider.tocCount > 0) {
            notices.add(SyncNotice.info("TABLE_OF_CONTENTS_SKIPPED", String.valueOf(decider.tocCount)));
        }
        return decider.accepted;
    }

    /** Decide que lineas son encabezados, siguiendo la numeracion de libros y capitulos. */
    private final class Decider {
        final Scan scan;
        final List<HeadingCandidate> doubtful;
        final List<SyncNotice> notices;
        final Map<Integer, Heading> accepted = new HashMap<>();
        Integer expectedBook;
        Integer expectedChapter;
        boolean prologue;
        boolean epilogue;
        int tocCount;

        Decider(Scan scan, List<HeadingCandidate> doubtful, List<SyncNotice> notices) {
            this.scan = scan;
            this.doubtful = doubtful;
            this.notices = notices;
            this.tocCount = scan.tocBlocks.size();
        }

        void consider(Line line, StructureRole role) {
            if (line.toc && role == null) {
                tocCount++;
                return;
            }
            if (role == StructureRole.TEXT) {
                return;
            }
            if (line.kind == null) {
                considerUnnumbered(line, role);
                return;
            }
            boolean sure = role == StructureRole.CHAPTER || line.score >= settings.acceptScore();
            List<SyncNotice> lineNotices = new ArrayList<>();
            boolean keep = switch (line.kind) {
                case PROLOGUE, EPILOGUE -> acceptSpecial(line, sure);
                case BOOK -> acceptBook(line, sure, lineNotices);
                case CHAPTER -> acceptChapter(line, role, sure, lineNotices);
            };
            if (keep) {
                accept(line, role, lineNotices);
            }
        }

        /** Una linea sin patron: capitulo si el administrador lo marco; dudosa si se parece a los capitulos. */
        private void considerUnnumbered(Line line, StructureRole role) {
            if (role == StructureRole.CHAPTER) {
                int number = expectedChapter == null ? 1 : expectedChapter;
                accepted.put(line.seq, new Heading(Kind.CHAPTER, number, line.text, null, line.anchor, 1,
                        List.of(SyncNotice.info(MARKED_BY_ADMIN, null))));
                expectedChapter = number + 1;
            } else if (line.headingish && scan.dominant != null && line.pageBreak
                    && line.signature.equals(scan.dominant)
                    && (line.next == null || line.next.kind == null)) {
                // Seguido de otro encabezado (titulo del documento, de una parte) no puede ser un capitulo.
                doubtful.add(new HeadingCandidate(line.seq, line.text, StructureRole.TEXT,
                        "HEADING_WITHOUT_NUMBER", 0.5));
            }
        }

        private boolean acceptSpecial(Line line, boolean sure) {
            boolean isPrologue = line.kind == Kind.PROLOGUE;
            if (!sure) {
                addDoubtful(doubtful, line, WEAK_SIGNALS);
                return false;
            }
            if (isPrologue ? prologue : epilogue) {
                notices.add(SyncNotice.error(isPrologue ? "DUPLICATE_PROLOGUE" : "DUPLICATE_EPILOGUE",
                        line.text, line.seq));
                doubtful.add(new HeadingCandidate(line.seq, line.text, StructureRole.TEXT,
                        "DUPLICATE_SECTION", line.score));
                return false;
            }
            if (isPrologue) {
                prologue = true;
            } else {
                epilogue = true;
            }
            expectedChapter = 1;
            return true;
        }

        private boolean acceptBook(Line line, boolean sure, List<SyncNotice> lineNotices) {
            if (!sure) {
                addDoubtful(doubtful, line, WEAK_SIGNALS);
                return false;
            }
            if (expectedBook != null && !expectedBook.equals(line.number)) {
                lineNotices.add(SyncNotice.warning("BOOK_NUMBERING", "expected " + expectedBook, line.seq));
            }
            expectedBook = line.number + 1;
            expectedChapter = 1;
            return true;
        }

        private boolean acceptChapter(Line line, StructureRole role, boolean sure, List<SyncNotice> lineNotices) {
            boolean fits = expectedChapter == null || expectedChapter.equals(line.number);
            if (role != StructureRole.CHAPTER && !confirmChapter(line, sure, fits)) {
                return false;
            }
            if (!fits) {
                lineNotices.add(SyncNotice.warning(line.number < expectedChapter ? "CHAPTER_NUMBER_REPEATED"
                        : "CHAPTER_NUMBERING", "expected " + expectedChapter, line.seq));
            }
            expectedChapter = line.number + 1;
            return true;
        }

        /** Sin marca del administrador, un capitulo dudoso o fuera de secuencia queda para revisar. */
        private boolean confirmChapter(Line line, boolean sure, boolean fits) {
            if (!sure) {
                if (line.score >= settings.doubtfulScore()) {
                    addDoubtful(doubtful, line, WEAK_SIGNALS);
                }
                return false;
            }
            if (!fits && line.score < settings.acceptScore() + SURE_MARGIN) {
                addDoubtful(doubtful, line, "NUMBER_OUT_OF_SEQUENCE");
                return false;
            }
            return true;
        }

        /** Acepta el encabezado, con su titulo (en la misma linea o en la siguiente) y su marcador. */
        private void accept(Line line, StructureRole role, List<SyncNotice> lineNotices) {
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
                lineNotices.add(SyncNotice.info(MARKED_BY_ADMIN, null));
            }
            accepted.put(line.seq, new Heading(line.kind, line.number, title, subtitle, anchorOf(line, subtitle),
                    line.score, lineNotices));
        }

        private String anchorOf(Line line, Integer subtitle) {
            if (line.anchor != null) {
                return line.anchor;
            }
            Line sub = subtitle == null ? null : scan.shortLines.get(subtitle);
            return sub == null ? null : sub.anchor;
        }

        /** La linea siguiente a "Capitulo 3" es su titulo si es corta, no es otro encabezado y destaca como titulo. */
        private boolean isSubtitle(Line next) {
            return next.kind == null && next.text.length() <= settings.maxHeadingLength()
                    && (next.headingish || next.formatted
                    || (!SENTENCE_END.matcher(next.text).find() && next.pageBreak));
        }
    }

    private static void addDoubtful(List<HeadingCandidate> doubtful, Line line, String reason) {
        doubtful.add(new HeadingCandidate(line.seq, line.text, StructureRole.TEXT, reason, line.score));
    }

    /**
     * Una linea corta sin forma de oracion: empieza con mayuscula, sin puntuacion final ni raya de dialogo, y con pocas
     * palabras ("Un viejo juramento").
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
            Integer declared = implicitChapter ? null : chapter.number();
            String anchor = implicitChapter ? null : chapter.anchor();
            double confidence = implicitChapter ? 1 : chapter.confidence();
            if (!implicitChapter) {
                chapterNotices.addAll(chapter.notices());
            }
            String title = chapterTitle(chapterNotices);
            int from = firstSeq();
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

        /** Titulo del capitulo en curso: el suyo, el de la seccion (prologo o epilogo sin capitulos) o uno generico. */
        private String chapterTitle(List<SyncNotice> chapterNotices) {
            String title;
            if (implicitChapter) {
                title = sectionTitle != null ? sectionTitle : defaultSpecialTitle();
            } else if (chapter.title() != null) {
                title = chapter.title();
            } else {
                title = "Capítulo " + chapter.number();
                chapterNotices.add(SyncNotice.info("TITLE_MISSING", null));
            }
            if (title.length() > co.com.canalavuuna.model.story.StoryText.MAX_TITLE) {
                title = title.substring(0, co.com.canalavuuna.model.story.StoryText.MAX_TITLE).strip();
                chapterNotices.add(SyncNotice.warning("TITLE_TRUNCATED", null));
            }
            return title;
        }

        private String defaultSpecialTitle() {
            return sectionKind == SectionKind.PROLOGUE ? "Prólogo" : "Epílogo";
        }

        private int firstSeq() {
            if (!chapterBlocks.isEmpty()) {
                return chapterBlocks.getFirst().seq();
            }
            return chapterSeq == null ? 0 : chapterSeq + 1;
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
