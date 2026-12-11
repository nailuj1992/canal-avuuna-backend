package co.com.canalavuuna.config;

import co.com.canalavuuna.model.youtube.SyncRun;
import co.com.canalavuuna.model.youtube.gateways.BackgroundRunner;
import co.com.canalavuuna.model.youtube.gateways.SyncRunRepository;
import co.com.canalavuuna.model.youtube.gateways.YoutubeChannelSource;
import co.com.canalavuuna.usecase.youtube.SyncYoutubeChannelUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Sincronizacion con YouTube: una vez al dia ({@code app.youtube.sync-cron}, UTC), a peticion desde el panel y, si
 * nunca se ha completado una, al arrancar. Una sola instancia del back (Railway): el candado es en memoria.
 */
@Configuration
@EnableScheduling
public class YoutubeSyncConfig {

    private static final Logger log = LoggerFactory.getLogger(YoutubeSyncConfig.class);

    private final SyncYoutubeChannelUseCase sync;
    private final YoutubeChannelSource source;
    private final SyncRunRepository runs;
    private final boolean enabled;

    public YoutubeSyncConfig(SyncYoutubeChannelUseCase sync, YoutubeChannelSource source, SyncRunRepository runs,
                             @Value("${app.youtube.sync-enabled:true}") boolean enabled) {
        this.sync = sync;
        this.source = source;
        this.runs = runs;
        this.enabled = enabled;
    }

    @Bean(destroyMethod = "shutdownNow")
    public ExecutorService youtubeSyncExecutor() {
        return Executors.newSingleThreadExecutor(Thread.ofVirtual().name("youtube-sync").factory());
    }

    @Bean
    public BackgroundRunner backgroundRunner(ExecutorService youtubeSyncExecutor) {
        return youtubeSyncExecutor::execute;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        sync.markInterruptedRuns();
        if (enabled && source.isConfigured() && runs.findLatestSuccessful().isEmpty()) {
            log.info("YouTube catalog was never synced: starting a first sync in the background");
            Thread.ofVirtual().name("youtube-first-sync").start(() -> run(SyncRun.Trigger.SCHEDULED));
        }
    }

    @Scheduled(cron = "${app.youtube.sync-cron:0 0 9 * * *}", zone = "UTC")
    public void daily() {
        if (enabled && source.isConfigured()) {
            run(SyncRun.Trigger.SCHEDULED);
        }
    }

    private void run(SyncRun.Trigger trigger) {
        try {
            SyncRun run = sync.execute(trigger);
            if (run.getStatus() == SyncRun.Status.SUCCESS) {
                log.info("YouTube sync finished: {} videos, {} shorts, {} playlists", run.getVideoCount(),
                        run.getShortCount(), run.getPlaylistCount());
            } else {
                log.warn("YouTube sync failed: {}", run.getError());
            }
        } catch (RuntimeException e) {
            log.warn("YouTube sync not started: {}", e.getMessage());
        }
    }
}
