package co.com.canalavuuna.model.story.gateways;

import co.com.canalavuuna.model.story.ChapterRelease;

/** Avisa fuera del sitio (un canal de Discord) que un capitulo ya se puede leer. */
public interface ChapterReleaseNotifier {

    /** Sin destino configurado no se anuncia nada y los capitulos quedan pendientes. */
    boolean isConfigured();

    /** Lanza {@code AnnouncementFailedException} si el destino lo rechaza o no responde. */
    void announce(ChapterRelease release);
}
