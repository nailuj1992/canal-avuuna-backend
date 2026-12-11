package co.com.canalavuuna.model.backup;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/** Un respaldo guardado. El nombre lo pone el servidor y lleva la fecha: {@code backup-20261211T080000Z.json}. */
public record BackupFile(String name, long sizeBytes, Instant createdAt) {

    private static final Pattern NAME = Pattern.compile("backup-\\d{8}T\\d{6}Z\\.json");
    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

    public static String nameFor(Instant at) {
        return "backup-" + STAMP.format(at) + ".json";
    }

    /** Solo nombres generados por {@link #nameFor}: nada de rutas ni archivos ajenos del bucket. */
    public static boolean isValidName(String name) {
        return name != null && NAME.matcher(name).matches();
    }
}
