package co.com.canalavuuna.usecase.story;

import co.com.canalavuuna.model.discord.Announcement;
import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.DiscordPurpose;
import co.com.canalavuuna.model.site.gateways.SiteLinks;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.BookOrder;
import co.com.canalavuuna.model.story.ChapterBatchRelease;
import co.com.canalavuuna.model.story.ChapterRelease;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;
import co.com.canalavuuna.usecase.discord.DeliverAnnouncementUseCase;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Anuncia en el canal de Discord de capitulos los que ya llegaron a su hora de publicacion y aun no se anunciaron. Lo
 * llama un job cada minuto, asi que cubre por igual los programados y los publicados "ahora", y tambien los que salieron mientras el back
 * estaba apagado (si no salieron hace mas de {@link #STALE_AFTER}).
 *
 * <p>Los capitulos del mismo libro que llegan juntos a una pasada (p. ej. varios programados a la misma hora) van en un
 * solo mensaje, con la plantilla {@code CHAPTER_BATCH}; uno solo usa la de siempre ({@code CHAPTER}).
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

    /** Mensajes por pasada. El webhook de Discord admite unas 5 peticiones cada 2 s: asi nunca se llega al limite. */
    static final int BATCH = 5;

    /** Capitulos que se leen por vuelta: de sobra para agrupar lo que sale junto. */
    static final int FETCH = 200;

    private static final int MAX_ROUNDS = 20;

    private final ChapterRepository chapters;
    private final BookRepository books;
    private final StoryRepository stories;
    private final SiteLinks links;
    private final DeliverAnnouncementUseCase delivery;
    private final Clock clock;

    public AnnounceReleasedChaptersUseCase(ChapterRepository chapters, BookRepository books, StoryRepository stories,
                                           SiteLinks links, DeliverAnnouncementUseCase delivery, Clock clock) {
        this.chapters = chapters;
        this.books = books;
        this.stories = stories;
        this.links = links;
        this.delivery = delivery;
        this.clock = clock;
    }

    /**
     * @return cuantos mensajes se enviaron en esta pasada. Sin canal conectado no hace nada y los capitulos quedan
     * pendientes. Si Discord rechaza un envio, lanza {@code DiscordRequestFailedException} (el error queda en el panel).
     */
    public int execute() {
        return delivery.channel(DiscordPurpose.CHAPTERS).map(this::announceTo).orElse(0);
    }

    private int announceTo(DiscordChannel channel) {
        Instant now = clock.instant();
        Instant staleBefore = now.minus(STALE_AFTER);
        int sent = 0;
        // Las vueltas solo se repiten al saltar capitulos viejos; el tope evita un bucle si una marca no se guardara.
        for (int round = 0; round < MAX_ROUNDS && sent < BATCH; round++) {
            List<ChapterSummary> pending = chapters.findUnannounced(now, FETCH);
            if (pending.isEmpty()) {
                return sent;
            }
            Map<UUID, List<ChapterSummary>> byBook = new LinkedHashMap<>();
            for (ChapterSummary chapter : pending) {
                if (chapter.publishAt().isBefore(staleBefore)) {
                    chapters.markAnnounced(chapter.id(), clock.instant());
                } else {
                    byBook.computeIfAbsent(chapter.bookId(), id -> new ArrayList<>()).add(chapter);
                }
            }
            sent += announceGroups(channel, inReadingOrder(byBook), sent);
        }
        return sent;
    }

    /**
     * Los grupos por hora de salida y, a la misma hora, los libros de un relato en orden de lectura (prologo, libros,
     * epilogo), para que el Libro II no se anuncie antes que el Libro I.
     */
    private List<List<ChapterSummary>> inReadingOrder(Map<UUID, List<ChapterSummary>> byBook) {
        Map<UUID, Book> found = new HashMap<>();
        byBook.keySet().forEach(id -> books.findById(id).ifPresent(book -> found.put(id, book)));
        Comparator<List<ChapterSummary>> order = Comparator.comparing(group -> group.getFirst().publishAt());
        order = order.thenComparing(group -> found.get(group.getFirst().bookId()),
                Comparator.nullsLast(Comparator.comparing(Book::getStoryId).thenComparing(BookOrder.READING)));
        return byBook.values().stream().sorted(order).toList();
    }

    /** Un mensaje por libro, hasta completar {@link #BATCH}; los libros que no caben quedan para la siguiente pasada. */
    private int announceGroups(DiscordChannel channel, Collection<List<ChapterSummary>> groups, int alreadySent) {
        int sent = 0;
        for (List<ChapterSummary> group : groups) {
            if (alreadySent + sent == BATCH) {
                return sent;
            }
            Optional<Announcement> announcement = announcement(group);
            if (announcement.isPresent()) {
                delivery.deliver(channel, announcement.get());
                sent++;
            }
            // Sin libro o relato (borrado entre la consulta y aqui): se marca sin anunciar.
            for (ChapterSummary chapter : group) {
                chapters.markAnnounced(chapter.id(), clock.instant());
            }
        }
        return sent;
    }

    private Optional<Announcement> announcement(List<ChapterSummary> group) {
        List<ChapterSummary> ordered = group.stream()
                .sorted(Comparator.comparingInt(ChapterSummary::position)).toList();
        if (ordered.size() == 1) {
            return release(ordered.getFirst()).map(Announcement.class::cast);
        }
        return release(ordered.getFirst()).map(first -> new ChapterBatchRelease(first.storyTitle(),
                first.bookTitle(), ordered.stream().map(ChapterSummary::title).toList(), first.url()));
    }

    private Optional<ChapterRelease> release(ChapterSummary chapter) {
        Optional<Book> book = books.findById(chapter.bookId());
        Optional<Story> story = book.flatMap(b -> stories.findById(b.getStoryId()));
        if (book.isEmpty() || story.isEmpty()) {
            return Optional.empty();
        }
        String url = links.chapterShareUrl(story.get().getSlug(), book.get().getSlug(), chapter.slug());
        return Optional.of(new ChapterRelease(chapter.id(), story.get().getTitle(), book.get().getTitle(),
                chapter.title(), url, chapter.publishAt()));
    }
}
