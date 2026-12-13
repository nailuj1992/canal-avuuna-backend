package co.com.canalavuuna.model.youtube.gateways;

import co.com.canalavuuna.model.youtube.TrackedUpload;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Videos del canal ya vistos por el job de anuncios. */
public interface TrackedUploadRepository {

    /** Nunca se ha visto ninguno: la primera pasada solo registra lo que ya existe, sin anunciarlo. */
    boolean isEmpty();

    Map<String, TrackedUpload> findByIds(Collection<String> videoIds);

    /** Estrenos y directos que esperan empezar, los mas proximos primero. */
    List<TrackedUpload> findPending(int limit);

    void save(TrackedUpload upload);
}
