package co.com.canalavuuna.config;

import co.com.canalavuuna.usecase.twitch.ManageTwitchLiveUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Revisa cada hora (y al arrancar) que Twitch siga teniendo la suscripcion a los directos del canal conectado. Twitch la
 * borra si el callback falla muchas veces (p. ej. el back estuvo caido): aqui se vuelve a crear.
 */
@Configuration
public class TwitchLiveConfig {

    private static final Logger log = LoggerFactory.getLogger(TwitchLiveConfig.class);

    private final ManageTwitchLiveUseCase twitch;

    public TwitchLiveConfig(ManageTwitchLiveUseCase twitch) {
        this.twitch = twitch;
    }

    @Scheduled(fixedDelayString = "${app.twitch.reconcile-interval:PT1H}",
            initialDelayString = "${app.twitch.reconcile-initial-delay:PT1M}")
    public void reconcile() {
        try {
            twitch.reconcile();
        } catch (RuntimeException e) {
            log.warn("Twitch subscription check failed, retrying next run: {}", e.getMessage());
        }
    }
}
