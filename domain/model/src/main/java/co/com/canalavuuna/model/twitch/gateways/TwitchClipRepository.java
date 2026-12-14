package co.com.canalavuuna.model.twitch.gateways;

import co.com.canalavuuna.model.shared.PageResult;
import co.com.canalavuuna.model.twitch.clip.ClipOrder;
import co.com.canalavuuna.model.twitch.clip.ClipSyncState;
import co.com.canalavuuna.model.twitch.clip.TwitchClip;

import java.util.List;
import java.util.Optional;

public interface TwitchClipRepository {

    /**
     * Reemplaza los clips en una transaccion: lo que no venga en la lista se borra. Los ocultos siguen ocultos (se
     * guardan aparte, por id), asi que {@code hidden} de la lista se ignora.
     */
    void replaceAll(List<TwitchClip> clips);

    /** Borra los clips (no la lista de ocultos). */
    void deleteAll();

    /** Clips paginados; {@code includeHidden} solo para el panel. */
    PageResult<TwitchClip> find(ClipOrder order, boolean includeHidden, int page, int size);

    long count(boolean includeHidden);

    /** Ocultos que estan en el catalogo. */
    long countHidden();

    boolean exists(String clipId);

    void setHidden(String clipId, boolean hidden);

    /** Todos los ids ocultos (tambien los que ya no estan en el catalogo), para los respaldos. */
    List<String> hiddenIds();

    Optional<ClipSyncState> findSyncState();

    void saveSyncState(ClipSyncState state);
}
