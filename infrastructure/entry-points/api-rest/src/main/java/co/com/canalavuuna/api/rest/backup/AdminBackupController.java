package co.com.canalavuuna.api.rest.backup;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.model.backup.BackupFile;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.usecase.backup.BackupSiteUseCase;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

/** Respaldos del sitio (solo administrador): descargar uno al momento, ver y descargar los guardados, crear uno. */
@RestController
@RequestMapping("/api/admin/backups")
public class AdminBackupController {

    private final BackupSiteUseCase backups;

    public AdminBackupController(BackupSiteUseCase backups) {
        this.backups = backups;
    }

    public record BackupListResponse(boolean configured, int keep, List<BackupFile> files) {
    }

    /** Sin almacenamiento configurado responde {@code configured=false}: el panel aun permite la descarga directa. */
    @GetMapping
    public ResponseEntity<ResponseBuilder> list() {
        boolean configured = backups.isStorageConfigured();
        return ResponseBuilder.success(new BackupListResponse(configured, BackupSiteUseCase.KEEP,
                configured ? backups.list() : List.of()), MessagesEnum.BACKUPS_FETCHED);
    }

    @PostMapping
    public ResponseEntity<ResponseBuilder> create() {
        return ResponseBuilder.success(backups.createNow(), MessagesEnum.BACKUP_CREATED);
    }

    /** El respaldo de este momento, sin guardarlo. */
    @GetMapping("/now")
    public ResponseEntity<byte[]> downloadNow() {
        return attachment(BackupFile.nameFor(Instant.now()), backups.download());
    }

    @GetMapping("/{name}")
    public ResponseEntity<byte[]> download(@PathVariable("name") String name) {
        return attachment(name, backups.read(name));
    }

    private static ResponseEntity<byte[]> attachment(String name, byte[] content) {
        return ResponseEntity.ok()
                .contentType(new MediaType("application", "json", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("avuuna-" + name, StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(content);
    }
}
