package co.com.canalavuuna.model.youtube.gateways;

import co.com.canalavuuna.model.youtube.ChannelSnapshot;

/** La API de YouTube para el canal configurado. */
public interface YoutubeChannelSource {

    /** false si falta la clave de la API o el id del canal: la sincronizacion queda desactivada. */
    boolean isConfigured();

    /** URL publica del canal (para el boton "Ver canal"), o null si no esta configurado. */
    String channelUrl();

    ChannelSnapshot fetchChannel();
}
