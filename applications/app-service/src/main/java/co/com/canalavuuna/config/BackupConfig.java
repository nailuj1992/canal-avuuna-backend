package co.com.canalavuuna.config;

import co.com.canalavuuna.model.backup.BackupFile;
import co.com.canalavuuna.usecase.backup.BackupSiteUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Respaldo semanal ({@code app.backup.cron}, UTC) al bucket privado de Supabase Storage. Al arrancar, si el ultimo
 * respaldo tiene mas de una semana (o no hay ninguno), se hace uno: Railway puede reiniciar el servicio justo a la hora
 * programada. Sin almacenamiento configurado no hace nada.
 */
@Configuration
public class BackupConfig {

    private static final Logger log = LoggerFactory.getLogger(BackupConfig.class);
    private static final Duration MAX_AGE = Duration.ofDays(7);

    private final BackupSiteUseCase backups;
    private final Clock clock;
    private final boolean enabled;

    public BackupConfig(BackupSiteUseCase backups, Clock clock,
                        @Value("${app.backup.enabled:true}") boolean enabled) {
        this.backups = backups;
        this.clock = clock;
        this.enabled = enabled;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        if (enabled && backups.isStorageConfigured()) {
            Thread.ofVirtual().name("backup-on-startup").start(() -> {
                try {
                    Instant latest = backups.latest();
                    if (latest == null || latest.isBefore(clock.instant().minus(MAX_AGE))) {
                        run();
                    }
                } catch (RuntimeException e) {
                    log.warn("Could not check the latest backup: {}", e.getMessage());
                }
            });
        }
    }

    @Scheduled(cron = "${app.backup.cron:0 0 8 * * SUN}", zone = "UTC")
    public void weekly() {
        if (enabled && backups.isStorageConfigured()) {
            run();
        }
    }

    private void run() {
        try {
            BackupFile file = backups.createNow();
            log.info("Backup stored: {} ({} bytes)", file.name(), file.sizeBytes());
        } catch (RuntimeException e) {
            log.warn("Backup failed: {}", e.getMessage());
        }
    }
}
