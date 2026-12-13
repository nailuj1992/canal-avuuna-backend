package co.com.canalavuuna.config;

import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
import co.com.canalavuuna.usecase.youtube.AnnounceYoutubeUploadsUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Anuncia en Discord los videos y Shorts nuevos del canal de YouTube, y los estrenos cuando empiezan: cada 2 minutos
 * ({@code app.youtube.announcement-interval}) mira los ultimos videos subidos (unas 2 unidades de cuota por pasada,
 * ~1500 al dia de las 10 000 gratuitas). Sin canal de YouTube conectado en el panel no anuncia nada.
 */
@Configuration
public class YoutubeAnnouncementConfig {

    private static final Logger log = LoggerFactory.getLogger(YoutubeAnnouncementConfig.class);

    private final AnnounceYoutubeUploadsUseCase announce;
    private final boolean enabled;

    public YoutubeAnnouncementConfig(AnnounceYoutubeUploadsUseCase announce,
                                     @Value("${app.youtube.announcements-enabled:true}") boolean enabled) {
        this.announce = announce;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${app.youtube.announcement-interval:PT2M}",
            initialDelayString = "${app.youtube.announcement-initial-delay:PT45S}")
    public void announceUploads() {
        if (!enabled) {
            return;
        }
        try {
            int count = announce.execute();
            if (count > 0) {
                log.info("Announced {} YouTube video(s) on Discord", count);
            }
        } catch (DiscordRequestFailedException e) {
            log.warn("YouTube announcement failed, retrying next run: {}", e.getDetail());
        } catch (RuntimeException e) {
            // Sin la excepcion completa: el error de la API de YouTube ya trae lo util (recurso, estado, motivo).
            log.warn("YouTube announcement failed, retrying next run: {}", e.getMessage());
        }
    }
}
