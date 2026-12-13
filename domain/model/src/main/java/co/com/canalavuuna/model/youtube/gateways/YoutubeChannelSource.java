package co.com.canalavuuna.model.youtube.gateways;

import co.com.canalavuuna.model.youtube.ChannelSnapshot;
import co.com.canalavuuna.model.youtube.UploadState;

import java.util.List;

/** La API de YouTube para el canal configurado. */
public interface YoutubeChannelSource {

    /** false si falta la clave de la API o el id del canal: la sincronizacion queda desactivada. */
    boolean isConfigured();

    /** URL publica del canal (para el boton "Ver canal"), o null si no esta configurado. */
    String channelUrl();

    ChannelSnapshot fetchChannel();

    /** Ids de los ultimos videos publicos subidos (incluye estrenos y directos programados), el mas nuevo primero. */
    List<String> latestUploadIds(int max);

    /** Estado actual de esos videos. Los que ya no son publicos (o se borraron) no aparecen. */
    List<UploadState> fetchUploadStates(List<String> videoIds);
}
