package co.com.canalavuuna.model.youtube.gateways;

import co.com.canalavuuna.model.youtube.SyncRun;

import java.util.List;
import java.util.Optional;

public interface SyncRunRepository {

    SyncRun save(SyncRun run);

    Optional<SyncRun> findLatest();

    Optional<SyncRun> findLatestSuccessful();

    List<SyncRun> findRunning();
}
