package co.com.canalavuuna.config;

import co.com.canalavuuna.model.exception.CustomException;
import co.com.canalavuuna.usecase.story.AnnounceReleasedChaptersUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Anuncia en Discord los capitulos que acaban de salir: cada minuto ({@code app.discord.poll-interval}) busca los que ya
 * llegaron a su hora y aun no se anunciaron. No hay un temporizador por capitulo: si el back estuvo apagado, la primera
 * pasada anuncia lo que salio mientras tanto. Sin webhook configurado no hace nada.
 */
@Configuration
public class ChapterAnnouncementConfig {

    private static final Logger log = LoggerFactory.getLogger(ChapterAnnouncementConfig.class);

    private final AnnounceReleasedChaptersUseCase announce;
    private final boolean enabled;

    public ChapterAnnouncementConfig(AnnounceReleasedChaptersUseCase announce,
                                     @Value("${app.discord.announcements-enabled:true}") boolean enabled) {
        this.announce = announce;
        this.enabled = enabled;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        if (!enabled || !announce.isConfigured()) {
            log.info("Chapter announcements on Discord are disabled: set DISCORD_CHAPTERS_WEBHOOK_URL to enable them");
        }
    }

    @Scheduled(fixedDelayString = "${app.discord.poll-interval:PT1M}",
            initialDelayString = "${app.discord.initial-delay:PT30S}")
    public void announceReleased() {
        if (!enabled || !announce.isConfigured()) {
            return;
        }
        try {
            int count = announce.execute();
            if (count > 0) {
                log.info("Announced {} chapter(s) on Discord", count);
            }
        } catch (CustomException e) {
            // Los pendientes se reintentan en la siguiente pasada.
            log.warn("Chapter announcement failed, retrying next run: {}", e.getErrors().getFirst().details());
        } catch (RuntimeException e) {
            log.warn("Chapter announcement failed, retrying next run: {}", e.getClass().getSimpleName());
        }
    }
}
