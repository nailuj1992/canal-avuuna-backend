package co.com.canalavuuna.usecase.youtube;

import co.com.canalavuuna.model.youtube.SyncRun;
import co.com.canalavuuna.model.youtube.exceptions.SyncTooSoonException;
import co.com.canalavuuna.model.youtube.gateways.BackgroundRunner;
import co.com.canalavuuna.model.youtube.gateways.SyncRunRepository;

import java.time.Clock;
import java.time.Duration;

/**
 * Sincronizacion pedida desde el panel: valida y registra la corrida en la peticion (los errores llegan al panel) y
 * hace el trabajo en segundo plano. Un minuto minimo entre corridas protege la cuota de la API.
 */
public class RequestYoutubeSyncUseCase {

    static final Duration COOLDOWN = Duration.ofMinutes(1);

    private final SyncYoutubeChannelUseCase sync;
    private final SyncRunRepository runs;
    private final BackgroundRunner runner;
    private final Clock clock;

    public RequestYoutubeSyncUseCase(SyncYoutubeChannelUseCase sync, SyncRunRepository runs, BackgroundRunner runner,
                                     Clock clock) {
        this.sync = sync;
        this.runs = runs;
        this.runner = runner;
        this.clock = clock;
    }

    public SyncRun execute() {
        runs.findLatest()
                .filter(last -> !last.isRunning())
                .filter(last -> last.getStartedAt().plus(COOLDOWN).isAfter(clock.instant()))
                .ifPresent(last -> {
                    throw new SyncTooSoonException();
                });
        SyncRun run = sync.begin(SyncRun.Trigger.MANUAL);
        runner.run(() -> sync.complete(run));
        return run;
    }
}
