package co.com.canalavuuna.api.rest.twitch;

import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
import co.com.canalavuuna.model.twitch.TwitchLiveSettings;
import co.com.canalavuuna.usecase.twitch.ManageTwitchLiveSettingsUseCase;
import co.com.canalavuuna.usecase.twitch.ManageTwitchLiveUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Anuncia un directo fuera de la peticion de Twitch. Espera lo que diga el panel antes (por defecto un minuto: Twitch
 * tarda en listar el directo con su titulo y categoria, y mas aun en generar la captura de la tarjeta) y, si Discord
 * falla, reintenta unas veces.
 */
@Component
public class TwitchStreamOnlineDispatcher implements DisposableBean {

    static final int MAX_ATTEMPTS = 3;
    private static final Logger log = LoggerFactory.getLogger(TwitchStreamOnlineDispatcher.class);

    private final ManageTwitchLiveUseCase twitch;
    private final ManageTwitchLiveSettingsUseCase settings;
    private final Duration retryDelay;
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "twitch-live-announcer");
        thread.setDaemon(true);
        return thread;
    });

    public TwitchStreamOnlineDispatcher(ManageTwitchLiveUseCase twitch, ManageTwitchLiveSettingsUseCase settings,
                                        @Value("${app.twitch.retry-delay:PT30S}") Duration retryDelay) {
        this.twitch = twitch;
        this.settings = settings;
        this.retryDelay = retryDelay;
    }

    public void dispatch(String broadcasterId, String streamId, String login, String displayName) {
        schedule(broadcasterId, streamId, login, displayName, 1, announceDelay());
    }

    private Duration announceDelay() {
        try {
            return Duration.ofSeconds(settings.settings().announceDelaySeconds());
        } catch (RuntimeException e) {
            log.warn("Could not read the Twitch live settings, using the default wait: {}", e.getMessage());
            return Duration.ofSeconds(TwitchLiveSettings.DEFAULT_ANNOUNCE_DELAY_SECONDS);
        }
    }

    private void schedule(String broadcasterId, String streamId, String login, String displayName, int attempt,
                          Duration delay) {
        executor.schedule(() -> run(broadcasterId, streamId, login, displayName, attempt), delay.toMillis(),
                TimeUnit.MILLISECONDS);
    }

    private void run(String broadcasterId, String streamId, String login, String displayName, int attempt) {
        try {
            if (twitch.streamOnline(broadcasterId, streamId, login, displayName)) {
                log.info("Twitch live announced on Discord");
            }
        } catch (DiscordRequestFailedException e) {
            log.warn("Twitch live announcement failed (attempt {}/{}): {}", attempt, MAX_ATTEMPTS, e.getDetail());
            if (attempt < MAX_ATTEMPTS) {
                schedule(broadcasterId, streamId, login, displayName, attempt + 1, retryDelay);
            }
        } catch (RuntimeException e) {
            log.error("Twitch live announcement failed", e);
        }
    }

    @Override
    public void destroy() {
        executor.shutdownNow();
    }
}
