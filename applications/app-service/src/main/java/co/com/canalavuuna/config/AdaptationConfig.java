package co.com.canalavuuna.config;

import co.com.canalavuuna.model.adaptation.AdaptationSettings;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationWorker;
import co.com.canalavuuna.usecase.adaptation.GenerateAdaptationUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Adaptaciones con IA ({@code app.adaptation.*}). Las generaciones corren en un ejecutor propio de hilos virtuales con
 * concurrencia limitada (no hace falta una cola externa: Railway ejecuta una sola instancia y la cola real son las
 * filas QUEUED de la base de datos, que se recuperan al arrancar).
 */
@Configuration
public class AdaptationConfig {

    private static final Logger log = LoggerFactory.getLogger(AdaptationConfig.class);

    private final ObjectProvider<GenerateAdaptationUseCase> generate;

    public AdaptationConfig(ObjectProvider<GenerateAdaptationUseCase> generate) {
        this.generate = generate;
    }

    @Bean
    public AdaptationSettings adaptationSettings(Environment env) {
        return new AdaptationSettings(
                env.getProperty("app.adaptation.max-generations-per-day", Integer.class, 30),
                env.getProperty("app.adaptation.max-source-characters", Integer.class, 200_000),
                env.getProperty("app.adaptation.chunk-characters", Integer.class, 12_000),
                env.getProperty("app.adaptation.max-attempts", Integer.class, 3),
                env.getProperty("app.adaptation.retry-backoff", Duration.class, Duration.ofSeconds(5)),
                env.getProperty("app.adaptation.max-output-tokens", Integer.class, 16_000),
                env.getProperty("app.adaptation.input-price-per-million", BigDecimal.class, BigDecimal.ZERO),
                env.getProperty("app.adaptation.output-price-per-million", BigDecimal.class, BigDecimal.ZERO));
    }

    @Bean(destroyMethod = "shutdownNow")
    public ExecutorService adaptationExecutor(Environment env) {
        int concurrency = Math.max(1, env.getProperty("app.adaptation.concurrency", Integer.class, 2));
        return Executors.newFixedThreadPool(concurrency, Thread.ofVirtual().name("adaptation-", 0).factory());
    }

    @Bean
    public AdaptationWorker adaptationWorker(ExecutorService adaptationExecutor) {
        return adaptationExecutor::execute;
    }

    /** Lo que un reinicio dejo a medias: EN CURSO -> fallido; EN COLA -> se vuelve a encolar. */
    @EventListener(ApplicationReadyEvent.class)
    public void recover() {
        try {
            generate.getObject().recover();
        } catch (RuntimeException e) {
            log.warn("Adaptation generations could not be recovered: {}", e.getMessage());
        }
    }
}
