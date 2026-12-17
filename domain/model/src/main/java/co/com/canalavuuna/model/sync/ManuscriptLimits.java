package co.com.canalavuuna.model.sync;

import co.com.canalavuuna.model.sync.exceptions.SyncException;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Limites de recursos de una sincronizacion. El navegador aplica los mismos antes de enviar, pero el back los vuelve a
 * comprobar: nunca confia en lo que recibe.
 *
 * @param maxBlocks        bloques por documento
 * @param maxBlocksPerChunk bloques por envio
 * @param maxTextLength    caracteres de texto del documento entero
 * @param maxBlockText     caracteres de texto en un bloque
 * @param maxRunsPerBlock  trozos con formato por bloque
 * @param maxImages        imagenes por documento
 * @param maxImageBytes    bytes por imagen
 * @param maxTotalImageBytes bytes de todas las imagenes de una sesion
 * @param maxChapters      capitulos detectados por documento
 * @param maxOpenSessions  sesiones abiertas a la vez (sin aplicar ni cancelar)
 * @param maxPages         paginas de un PDF (el numero de pagina de un bloque no puede pasar de aqui)
 */
public record ManuscriptLimits(int maxBlocks, int maxBlocksPerChunk, long maxTextLength, int maxBlockText,
                               int maxRunsPerBlock, int maxImages, int maxImageBytes, long maxTotalImageBytes,
                               int maxChapters, int maxOpenSessions, int maxPages) {

    public static final ManuscriptLimits DEFAULTS = new ManuscriptLimits(300_000, 5_000, 40_000_000L, 50_000, 2_000,
            400, 5 * 1024 * 1024, 80L * 1024 * 1024, 3_000, 3, 3_000);

    private static final Set<String> ALIGNMENTS = Set.of("left", "center", "right", "justify");
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern CODE = Pattern.compile("[A-Z0-9_]{1,40}");
    /** Marcador de Word con el id de un capitulo: "ca-" y el UUID. */
    public static final Pattern ANCHOR = Pattern.compile("ca-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final int MAX_STYLE = 120;
    private static final int MAX_ALT = 300;
    private static final int MAX_WARNINGS = 20;
    private static final int MAX_LIST_LEVEL = 8;

    /** Comprueba un envio de bloques (en orden, empezando en {@code firstSeq}); devuelve los caracteres de texto. */
    public long check(List<ManuscriptBlock> blocks, int firstSeq) {
        if (blocks == null || blocks.isEmpty() || blocks.size() > maxBlocksPerChunk) {
            throw SyncException.invalidManuscript("a chunk must have between 1 and " + maxBlocksPerChunk + " blocks");
        }
        long text = 0;
        int expected = firstSeq;
        for (ManuscriptBlock block : blocks) {
            if (block == null || block.seq() != expected++) {
                throw SyncException.invalidManuscript("blocks must be sent in order without gaps");
            }
            text += checkBlock(block);
        }
        return text;
    }

    private long checkBlock(ManuscriptBlock b) {
        if (b.type() == null) {
            throw invalid(b, "has no type");
        }
        long length = checkText(b);
        checkList(b);
        checkImage(b);
        checkFormat(b);
        return length;
    }

    private static SyncException invalid(ManuscriptBlock b, String problem) {
        return SyncException.invalidManuscript("block " + b.seq() + " " + problem);
    }

    private long checkText(ManuscriptBlock b) {
        if (b.runs().size() > maxRunsPerBlock) {
            throw invalid(b, "has too many text runs");
        }
        long length = 0;
        for (ManuscriptRun run : b.runs()) {
            length += run.text().length();
            if (run.text().indexOf('\u0000') >= 0) {
                throw invalid(b, "has invalid characters");
            }
        }
        if (length > maxBlockText) {
            throw invalid(b, "is too long");
        }
        if (!b.isTextual() && !b.runs().isEmpty()) {
            throw invalid(b, "cannot have text");
        }
        return length;
    }

    private static void checkList(ManuscriptBlock b) {
        if (b.type() != BlockType.LIST_ITEM) {
            return;
        }
        ListInfo list = b.list();
        if (list == null || list.level() < 0 || list.level() > MAX_LIST_LEVEL
                || (list.start() != null && list.start() < 0)) {
            throw invalid(b, "has an invalid list");
        }
    }

    private static void checkImage(ManuscriptBlock b) {
        if (b.type() != BlockType.IMAGE) {
            if (b.imageSha256() != null) {
                throw invalid(b, "cannot reference an image");
            }
            return;
        }
        if (!isSha256(b.imageSha256())) {
            throw invalid(b, "has an invalid image reference");
        }
        if (b.imageAlt() != null && b.imageAlt().length() > MAX_ALT) {
            throw invalid(b, "has a too long image description");
        }
    }

    private void checkFormat(ManuscriptBlock b) {
        if (b.align() != null && !ALIGNMENTS.contains(b.align())) {
            throw invalid(b, "has an invalid alignment");
        }
        if (b.outlineLevel() != null && (b.outlineLevel() < 0 || b.outlineLevel() > 9)) {
            throw invalid(b, "has an invalid outline level");
        }
        Double size = b.relativeSize();
        if (size != null && (size.isNaN() || size <= 0 || size > 20)) {
            throw invalid(b, "has an invalid font size");
        }
        checkMetadata(b);
    }

    private void checkMetadata(ManuscriptBlock b) {
        if (tooLong(b.styleId()) || tooLong(b.styleName())) {
            throw invalid(b, "has a too long style name");
        }
        if (b.anchor() != null && !ANCHOR.matcher(b.anchor()).matches()) {
            throw invalid(b, "has an invalid anchor");
        }
        if (b.page() != null && (b.page() < 1 || b.page() > maxPages)) {
            throw invalid(b, "has an invalid page");
        }
        if (b.warnings().size() > MAX_WARNINGS || b.warnings().stream().anyMatch(w -> w == null
                || !CODE.matcher(w).matches())) {
            throw invalid(b, "has invalid warnings");
        }
    }

    private static boolean tooLong(String value) {
        return value != null && value.length() > MAX_STYLE;
    }

    /** Huella valida (64 hex en minusculas). */
    public static boolean isSha256(String value) {
        return value != null && SHA256.matcher(value).matches();
    }
}
