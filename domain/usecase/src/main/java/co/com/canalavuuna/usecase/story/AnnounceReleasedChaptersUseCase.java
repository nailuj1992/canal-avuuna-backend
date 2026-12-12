package co.com.canalavuuna.usecase.story;

import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
import co.com.canalavuuna.model.discord.gateways.DiscordChannelRepository;
import co.com.canalavuuna.model.discord.gateways.DiscordClient;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.ChapterRelease;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Anuncia en el canal de Discord conectado desde el panel los capitulos cuya hora de publicacion ya llego y que aun no se anunciaron. Lo llama un job cada
 * minuto, asi que cubre por igual los programados y los publicados "ahora", y tambien los que salieron mientras el back
 * estaba apagado (si no salieron hace mas de {@link #STALE_AFTER}).
 *
 * <p>Un capitulo se marca como anunciado solo despues de que el destino acepto el aviso: si el envio falla, se detiene
 * (el resto sigue en orden en la siguiente pasada) y la excepcion sube al job. Si el envio sale pero la marca no se
 * guarda, el capitulo se anunciaria dos veces: se prefiere eso a perder un anuncio.
 *
 * <p>Despublicar no borra la marca: volver a publicar un capitulo ya anunciado no lo anuncia de nuevo.
 */
public class AnnounceReleasedChaptersUseCase {

    /**
     * Un capitulo que salio hace mas que esto ya no es novedad: se marca sin anunciar. Cubre un back caido varios dias o
     * un webhook que se configura cuando ya hay capitulos publicados.
     */
    static final Duration STALE_AFTER = Duration.ofDays(2);

    /** Por pasada. El webhook de Discord admite unas 5 peticiones cada 2 s: asi nunca se llega al limite. */
    static final int BATCH = 5;

    private static final int MAX_ROUNDS = 20;

    private final ChapterRepository chapters;
    private final BookRepository books;
    private final StoryRepository stories;
    private final DiscordChannelRepository channels;
    private final DiscordClient discord;
    private final Clock clock;

    public AnnounceReleasedChaptersUseCase(ChapterRepository chapters, BookRepository books, StoryRepository stories,
                                           DiscordChannelRepository channels, DiscordClient discord, Clock clock) {
        this.chapters = chapters;
        this.books = books;
        this.stories = stories;
        this.channels = channels;
        this.discord = discord;
        this.clock = clock;
    }

    /**
     * @return cuantos capitulos se anunciaron en esta pasada. Sin canal conectado no hace nada y los capitulos quedan
     * pendientes.
     */
    public int execute() {
        DiscordChannel channel = channels.find().orElse(null);
        if (channel == null) {
            return 0;
        }
        int announced;
        try {
            announced = announceTo(channel);
        } catch (DiscordRequestFailedException e) {
            // Visible en el panel (p. ej. el webhook se borro en Discord: hay que reconectar).
            channels.recordResult(channel.webhookId(), e.getDetail(), clock.instant());
            throw e;
        }
        if (announced > 0 && channel.lastError() != null) {
            channels.recordResult(channel.webhookId(), null, clock.instant());
        }
        return announced;
    }

    private int announceTo(DiscordChannel channel) {
        Instant now = clock.instant();
        Instant staleBefore = now.minus(STALE_AFTER);
        int announced = 0;
        // Las vueltas solo se repiten al saltar capitulos viejos; el tope evita un bucle si una marca no se guardara.
        for (int round = 0; round < MAX_ROUNDS && announced < BATCH; round++) {
            List<ChapterSummary> pending = chapters.findUnannounced(now, BATCH);
            if (pending.isEmpty()) {
                return announced;
            }
            for (ChapterSummary chapter : pending) {
                Optional<ChapterRelease> release = chapter.publishAt().isBefore(staleBefore) ? Optional.empty()
                        : release(chapter);
                if (release.isPresent()) {
                    if (announced == BATCH) {
                        return announced;
                    }
                    discord.announce(channel, release.get());
                    announced++;
                }
                // Viejo, o sin libro o relato (borrado entre la consulta y aqui): se marca sin anunciar.
                chapters.markAnnounced(chapter.id(), clock.instant());
            }
        }
        return announced;
    }

    private Optional<ChapterRelease> release(ChapterSummary chapter) {
        Optional<Book> book = books.findById(chapter.bookId());
        Optional<Story> story = book.flatMap(b -> stories.findById(b.getStoryId()));
        if (book.isEmpty() || story.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new ChapterRelease(chapter.id(), story.get().getTitle(), story.get().getSlug(),
                book.get().getTitle(), book.get().getSlug(), chapter.title(), chapter.slug(), chapter.publishAt()));
    }
}
