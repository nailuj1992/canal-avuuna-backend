package co.com.canalavuuna.usecase.sync;

import co.com.canalavuuna.model.sync.SyncSession;
import co.com.canalavuuna.model.sync.gateways.SyncSessionRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * Tarea periodica: cancela las sincronizaciones caducadas y borra los datos temporales (bloques, imagenes y textos
 * convertidos) de las terminadas. Nunca toca los relatos ni el almacenamiento de imagenes.
 */
public class PurgeExpiredSyncSessionsUseCase {

    private final SyncSessionRepository sessions;
    private final Clock clock;

    public PurgeExpiredSyncSessionsUseCase(SyncSessionRepository sessions, Clock clock) {
        this.sessions = sessions;
        this.clock = clock;
    }

    /** Devuelve cuantas sesiones se purgaron. */
    public int purge() {
        Instant now = clock.instant();
        int purged = 0;
        for (UUID id : sessions.findPurgeable(now)) {
            SyncSession session = sessions.findById(id).orElse(null);
            if (session == null) {
                continue;
            }
            if (session.getStatus().isOpen()) {
                session.cancel(now);
                sessions.save(session);
            }
            sessions.purgeData(id);
            purged++;
        }
        return purged;
    }
}
