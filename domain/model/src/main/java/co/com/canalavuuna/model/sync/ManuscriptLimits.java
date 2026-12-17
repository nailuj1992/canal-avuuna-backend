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
 * @param maxTextLength    caracteres de texto en todo el documento
 * @param maxBlockText     caracteres de texto en un bloque
 * @param maxRunsPerBlock  trozos con formato por bloque
 * @param maxImages        imagenes por documento
 * @param maxImageBytes    bytes por imagen
 * @param maxTotalImageBytes bytes de todas las imagenes de una sesion
 * @param maxChapters      capitulos detectados por documento
 * @param maxOpenSessions  sesiones abiertas a la vez (sin aplicar ni cancelar)
 */
public record ManuscriptLimits(int maxBlocks, int maxBlocksPerChunk, long maxTextLength, int maxBlockText,
                               int maxRunsPerBlock, int maxImages, int maxImageBytes, long maxTotalImageBytes,
                               int maxChapters, int maxOpenSessions) {

    public static final ManuscriptLimits DEFAULTS = new ManuscriptLimits(300_000, 5_000, 40_000_000L, 50_000, 2_000,
            400, 5 * 1024 * 1024, 80L * 1024 * 1024, 3_000, 3);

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
            throw SyncException.invalidManuscript("block " + b.seq() + " has no type");
        }
        if (b.runs().size() > maxRunsPerBlock) {
            throw SyncException.invalidManuscript("block " + b.seq() + " has too many text runs");
        }
        long length = 0;
        for (ManuscriptRun run : b.runs()) {
            length += run.text().length();
            if (run.text().indexOf('\u0000') >= 0) {
                throw SyncException.invalidManuscript("block " + b.seq() + " has invalid characters");
            }
        }
        if (length > maxBlockText) {
            throw SyncException.invalidManuscript("block " + b.seq() + " is too long");
        }
        if (!b.isTextual() && !b.runs().isEmpty()) {
            throw SyncException.invalidManuscript("block " + b.seq() + " cannot have text");
        }
        if (b.type() == BlockType.LIST_ITEM && (b.list() == null || b.list().level() < 0
                || b.list().level() > MAX_LIST_LEVEL || (b.list().start() != null && b.list().start() < 0))) {
            throw SyncException.invalidManuscript("block " + b.seq() + " has an invalid list");
        }
        if (b.type() == BlockType.IMAGE) {
            if (b.imageSha256() == null || !SHA256.matcher(b.imageSha256()).matches()) {
                throw SyncException.invalidManuscript("block " + b.seq() + " has an invalid image reference");
            }
            if (b.imageAlt() != null && b.imageAlt().length() > MAX_ALT) {
                throw SyncException.invalidManuscript("block " + b.seq() + " has a too long image description");
            }
        } else if (b.imageSha256() != null) {
            throw SyncException.invalidManuscript("block " + b.seq() + " cannot reference an image");
        }
        if (b.align() != null && !ALIGNMENTS.contains(b.align())) {
            throw SyncException.invalidManuscript("block " + b.seq() + " has an invalid alignment");
        }
        if (b.outlineLevel() != null && (b.outlineLevel() < 0 || b.outlineLevel() > 9)) {
            throw SyncException.invalidManuscript("block " + b.seq() + " has an invalid outline level");
        }
        if (b.relativeSize() != null && (b.relativeSize().isNaN() || b.relativeSize() <= 0 || b.relativeSize() > 20)) {
            throw SyncException.invalidManuscript("block " + b.seq() + " has an invalid font size");
        }
        if (tooLong(b.styleId()) || tooLong(b.styleName())) {
            throw SyncException.invalidManuscript("block " + b.seq() + " has a too long style name");
        }
        if (b.anchor() != null && !ANCHOR.matcher(b.anchor()).matches()) {
            throw SyncException.invalidManuscript("block " + b.seq() + " has an invalid anchor");
        }
        if (b.page() != null && b.page() < 1) {
            throw SyncException.invalidManuscript("block " + b.seq() + " has an invalid page");
        }
        if (b.warnings().size() > MAX_WARNINGS || b.warnings().stream().anyMatch(w -> w == null
                || !CODE.matcher(w).matches())) {
            throw SyncException.invalidManuscript("block " + b.seq() + " has invalid warnings");
        }
        return length;
    }

    private static boolean tooLong(String value) {
        return value != null && value.length() > MAX_STYLE;
    }

    /** Huella valida (64 hex en minusculas). */
    public static boolean isSha256(String value) {
        return value != null && SHA256.matcher(value).matches();
    }
}
