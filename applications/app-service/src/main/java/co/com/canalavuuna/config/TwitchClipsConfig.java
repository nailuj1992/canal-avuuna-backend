package co.com.canalavuuna.config;

import co.com.canalavuuna.usecase.twitch.SyncTwitchClipsUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Sincroniza los clips de Twitch cada pocas horas ({@code app.twitch.clips-sync-interval}) y poco despues de arrancar.
 * Sin aplicacion de Twitch o sin canal no hace nada.
 */
@Configuration
public class TwitchClipsConfig {

    private static final Logger log = LoggerFactory.getLogger(TwitchClipsConfig.class);

    private final SyncTwitchClipsUseCase sync;

    public TwitchClipsConfig(SyncTwitchClipsUseCase sync) {
        this.sync = sync;
    }

    @Scheduled(fixedDelayString = "${app.twitch.clips-sync-interval:PT3H}",
            initialDelayString = "${app.twitch.clips-sync-initial-delay:PT2M}")
    public void syncClips() {
        try {
            sync.scheduled();
        } catch (RuntimeException e) {
            log.warn("Twitch clips sync failed, retrying next run: {}", e.getMessage());
        }
    }
}
