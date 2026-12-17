package co.com.canalavuuna.config;

import co.com.canalavuuna.model.sync.DetectionSettings;
import co.com.canalavuuna.model.sync.ManuscriptLimits;
import co.com.canalavuuna.model.sync.MatchingThresholds;
import co.com.canalavuuna.model.sync.SyncSettings;
import co.com.canalavuuna.model.image.gateways.ImageStorage;
import co.com.canalavuuna.model.image.gateways.StoryImageRepository;
import co.com.canalavuuna.model.shared.gateways.IdGenerator;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.sync.gateways.RichTextCodec;
import co.com.canalavuuna.model.sync.gateways.SyncPlanWriter;
import co.com.canalavuuna.usecase.sync.PurgeExpiredSyncSessionsUseCase;
import co.com.canalavuuna.usecase.sync.SyncComparer;
import co.com.canalavuuna.usecase.sync.SyncImages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Sincronizacion de documentos: limites, deteccion y umbrales de emparejamiento ({@code app.sync.*}; sin configurar,
 * los valores por defecto, que son conservadores) y la purga periodica de las sesiones caducadas.
 */
@Configuration
public class SyncConfig {

    private static final Logger log = LoggerFactory.getLogger(SyncConfig.class);

    private final PurgeExpiredSyncSessionsUseCase purge;

    public SyncConfig(PurgeExpiredSyncSessionsUseCase purge) {
        this.purge = purge;
    }

    /** Donde quedan las imagenes del documento (lo usan el analisis y la aplicacion). */
    @Bean
    public SyncImages syncImages(ImageStorage storage, StoryImageRepository storyImages, IdGenerator ids) {
        return new SyncImages(storage, storyImages, ids);
    }

    /** Estado actual del relato frente al documento. */
    @Bean
    public SyncComparer syncComparer(BookRepository books, ChapterRepository chapters, RichTextCodec codec,
                                     SyncPlanWriter writer, SyncSettings settings) {
        return new SyncComparer(books, chapters, codec, writer, settings);
    }

    @Bean
    public SyncSettings syncSettings(Environment env) {
        ManuscriptLimits l = ManuscriptLimits.DEFAULTS;
        ManuscriptLimits limits = new ManuscriptLimits(
                env.getProperty("app.sync.limits.max-blocks", Integer.class, l.maxBlocks()),
                env.getProperty("app.sync.limits.max-blocks-per-chunk", Integer.class, l.maxBlocksPerChunk()),
                env.getProperty("app.sync.limits.max-text-length", Long.class, l.maxTextLength()),
                env.getProperty("app.sync.limits.max-block-text", Integer.class, l.maxBlockText()),
                env.getProperty("app.sync.limits.max-runs-per-block", Integer.class, l.maxRunsPerBlock()),
                env.getProperty("app.sync.limits.max-images", Integer.class, l.maxImages()),
                env.getProperty("app.sync.limits.max-image-bytes", Integer.class, l.maxImageBytes()),
                env.getProperty("app.sync.limits.max-total-image-bytes", Long.class, l.maxTotalImageBytes()),
                env.getProperty("app.sync.limits.max-chapters", Integer.class, l.maxChapters()),
                env.getProperty("app.sync.limits.max-open-sessions", Integer.class, l.maxOpenSessions()),
                env.getProperty("app.sync.limits.max-pages", Integer.class, l.maxPages()));
        DetectionSettings d = DetectionSettings.DEFAULTS;
        DetectionSettings detection = new DetectionSettings(
                env.getProperty("app.sync.detection.accept-score", Double.class, d.acceptScore()),
                env.getProperty("app.sync.detection.doubtful-score", Double.class, d.doubtfulScore()),
                env.getProperty("app.sync.detection.max-heading-length", Integer.class, d.maxHeadingLength()),
                env.getProperty("app.sync.detection.toc-run", Integer.class, d.tocRun()));
        MatchingThresholds m = MatchingThresholds.DEFAULTS;
        MatchingThresholds matching = new MatchingThresholds(
                env.getProperty("app.sync.matching.content-weight", Double.class, m.contentWeight()),
                env.getProperty("app.sync.matching.title-weight", Double.class, m.titleWeight()),
                env.getProperty("app.sync.matching.number-weight", Double.class, m.numberWeight()),
                env.getProperty("app.sync.matching.match-score", Double.class, m.matchScore()),
                env.getProperty("app.sync.matching.match-content", Double.class, m.matchContent()),
                env.getProperty("app.sync.matching.margin", Double.class, m.margin()),
                env.getProperty("app.sync.matching.candidate-content", Double.class, m.candidateContent()),
                env.getProperty("app.sync.matching.candidate-title", Double.class, m.candidateTitle()),
                env.getProperty("app.sync.matching.split-containment", Double.class, m.splitContainment()),
                env.getProperty("app.sync.matching.min-words-for-content", Integer.class, m.minWordsForContent()),
                env.getProperty("app.sync.matching.large-drop-ratio", Double.class, m.largeDropRatio()));
        return new SyncSettings(limits, detection, matching);
    }

    /** Cada hora: cancela las sincronizaciones caducadas y borra los datos temporales de las terminadas. */
    @Scheduled(cron = "${app.sync.purge-cron:0 17 * * * *}", zone = "UTC")
    public void purgeExpired() {
        try {
            int purged = purge.purge();
            if (purged > 0) {
                log.info("Purged {} document syncs", purged);
            }
        } catch (RuntimeException e) {
            log.warn("Document sync purge failed: {}", e.getMessage());
        }
    }
}
