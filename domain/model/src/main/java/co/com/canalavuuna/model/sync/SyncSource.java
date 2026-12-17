package co.com.canalavuuna.model.sync;

import co.com.canalavuuna.model.sync.exceptions.SyncException;

import java.util.regex.Pattern;

/**
 * El documento que se sincroniza (solo sus datos: el archivo nunca sale del navegador).
 *
 * @param sha256           huella del archivo, calculada por el navegador (informativa: identifica el documento en el
 *                         informe)
 * @param extractorVersion version del extractor que produjo los bloques
 */
public record SyncSource(String name, SourceKind kind, long size, String sha256, String extractorVersion) {

    private static final Pattern VERSION = Pattern.compile("[A-Za-z0-9._-]{1,40}");
    private static final int MAX_NAME = 255;

    public SyncSource {
        name = name == null ? "" : name.strip();
        if (name.isEmpty() || name.length() > MAX_NAME || name.chars().anyMatch(Character::isISOControl)) {
            throw SyncException.invalidManuscript("the file name is not valid");
        }
        if (kind == null) {
            throw SyncException.invalidManuscript("the format is required");
        }
        if (size <= 0) {
            throw SyncException.invalidManuscript("the file size is not valid");
        }
        if (!ManuscriptLimits.isSha256(sha256)) {
            throw SyncException.invalidManuscript("the file fingerprint is not valid");
        }
        if (extractorVersion == null || !VERSION.matcher(extractorVersion).matches()) {
            throw SyncException.invalidManuscript("the extractor version is not valid");
        }
    }
}
