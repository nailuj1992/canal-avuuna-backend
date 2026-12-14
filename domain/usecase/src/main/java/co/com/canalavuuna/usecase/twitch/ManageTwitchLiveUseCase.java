package co.com.canalavuuna.usecase.twitch;

import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.DiscordPurpose;
import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
import co.com.canalavuuna.model.twitch.TwitchChannel;
import co.com.canalavuuna.model.twitch.TwitchLive;
import co.com.canalavuuna.model.twitch.TwitchLogins;
import co.com.canalavuuna.model.twitch.TwitchStatus;
import co.com.canalavuuna.model.twitch.TwitchStream;
import co.com.canalavuuna.model.twitch.TwitchSubscription;
import co.com.canalavuuna.model.twitch.TwitchUser;
import co.com.canalavuuna.model.twitch.exceptions.TwitchNotConfiguredException;
import co.com.canalavuuna.model.twitch.exceptions.TwitchRequestFailedException;
import co.com.canalavuuna.model.twitch.exceptions.TwitchUserNotFoundException;
import co.com.canalavuuna.model.twitch.gateways.TwitchChannelRepository;
import co.com.canalavuuna.model.twitch.gateways.TwitchClient;
import co.com.canalavuuna.model.twitch.gateways.TwitchSubscriptionRepository;
import co.com.canalavuuna.usecase.discord.DeliverAnnouncementUseCase;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Los directos de Twitch: el canal se elige en el panel y Twitch avisa al back (EventSub {@code stream.online}) cuando
 * empieza un directo; el back lo anuncia en el canal de Discord de directos. Cuando termina no se anuncia nada.
 */
public class ManageTwitchLiveUseCase {

    private static final int SECRET_BYTES = 32;

    private final TwitchClient twitch;
    private final TwitchSubscriptionRepository subscriptions;
    private final DeliverAnnouncementUseCase delivery;
    private final TwitchChannelRepository channels;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public ManageTwitchLiveUseCase(TwitchClient twitch, TwitchSubscriptionRepository subscriptions,
                                   DeliverAnnouncementUseCase delivery, TwitchChannelRepository channels,
                                   Clock clock) {
        this.twitch = twitch;
        this.subscriptions = subscriptions;
        this.delivery = delivery;
        this.channels = channels;
        this.clock = clock;
    }

    /** Si la suscripcion esta esperando la verificacion de Twitch, pregunta como va. */
    public TwitchStatus status() {
        Optional<TwitchSubscription> current = subscriptions.find();
        if (twitch.isConfigured() && current.isPresent() && current.get().subscriptionId() != null
                && TwitchSubscription.PENDING.equals(current.get().status())) {
            try {
                TwitchSubscription sub = current.get();
                String status = twitch.subscriptionStatus(sub.subscriptionId()).orElse(TwitchSubscription.MISSING);
                if (!status.equals(sub.status())) {
                    TwitchSubscription updated = sub.withSubscription(sub.subscriptionId(), status, clock.instant());
                    subscriptions.save(updated);
                    current = Optional.of(updated);
                }
            } catch (TwitchRequestFailedException ignored) {
                // Se muestra el ultimo estado conocido.
            }
        }
        return new TwitchStatus(twitch.isConfigured(), current.orElse(null));
    }

    /**
     * Empieza a anunciar los directos de {@code login}. Reemplaza el canal que hubiera. Twitch verifica el callback en
     * segundos; mientras tanto el estado es "pendiente". Si los clips aun no tienen canal, toman este.
     */
    public TwitchSubscription connect(String login) {
        requireConfigured();
        TwitchUser user = twitch.findUser(TwitchLogins.normalize(login)).orElseThrow(TwitchUserNotFoundException::new);
        Optional<TwitchSubscription> previous = subscriptions.find();
        previous.map(TwitchSubscription::subscriptionId).ifPresent(this::unsubscribeQuietly);
        Instant now = clock.instant();
        if (channels.find().isEmpty()) {
            channels.save(TwitchChannel.of(user, now));
        }
        boolean sameChannel = previous.filter(p -> p.broadcasterId().equals(user.id())).isPresent();
        TwitchSubscription created = new TwitchSubscription(user.id(), user.login(), user.displayName(), null,
                newSecret(), TwitchSubscription.MISSING, sameChannel ? previous.get().lastStreamId() : null,
                sameChannel ? previous.get().lastAnnouncedAt() : null, now, now);
        return subscribe(created);
    }

    public void disconnect() {
        subscriptions.find().ifPresent(sub -> {
            subscriptions.delete();
            if (sub.subscriptionId() != null) {
                unsubscribeQuietly(sub.subscriptionId());
            }
        });
    }

    /**
     * Lo llama un job cada hora (y al arrancar): si Twitch perdio o revoco la suscripcion (p. ej. el callback fallo
     * muchas veces), la vuelve a crear.
     */
    public void reconcile() {
        if (!twitch.isConfigured()) {
            return;
        }
        Optional<TwitchSubscription> current = subscriptions.find();
        if (current.isEmpty()) {
            return;
        }
        TwitchSubscription sub = current.get();
        Optional<String> status = sub.subscriptionId() == null ? Optional.empty()
                : twitch.subscriptionStatus(sub.subscriptionId());
        if (status.filter(s -> s.equals(TwitchSubscription.ENABLED) || s.equals(TwitchSubscription.PENDING))
                .isPresent()) {
            subscriptions.save(sub.withSubscription(sub.subscriptionId(), status.get(), clock.instant()));
            return;
        }
        if (status.isPresent()) {
            unsubscribeQuietly(sub.subscriptionId());
        }
        subscribe(new TwitchSubscription(sub.broadcasterId(), sub.login(), sub.displayName(), null, newSecret(),
                TwitchSubscription.MISSING, sub.lastStreamId(), sub.lastAnnouncedAt(), sub.connectedAt(),
                clock.instant()));
    }

    /** Con que se firman los avisos de Twitch; vacio si no hay canal conectado. */
    public Optional<String> callbackSecret() {
        return subscriptions.find().map(TwitchSubscription::secret);
    }

    /** Twitch verifico el callback de esta suscripcion. */
    public void markVerified(String subscriptionId) {
        updateStatus(subscriptionId, TwitchSubscription.ENABLED);
    }

    /** Twitch revoco la suscripcion ({@code reason}: su nuevo estado); el job la vuelve a crear. */
    public void markRevoked(String subscriptionId, String reason) {
        updateStatus(subscriptionId, reason == null || reason.isBlank() ? TwitchSubscription.MISSING : reason);
    }

    /**
     * Empezo un directo: lo anuncia una sola vez (Twitch puede repetir el aviso).
     *
     * @return true si se anuncio.
     * @throws DiscordRequestFailedException si Discord lo rechazo: se puede reintentar.
     */
    public boolean streamOnline(String broadcasterId, String streamId, String login, String displayName) {
        DiscordChannel channel = delivery.channel(DiscordPurpose.LIVE).orElse(null);
        if (channel == null || streamId == null || streamId.isBlank()
                || !subscriptions.claimStream(broadcasterId, streamId, clock.instant())) {
            return false;
        }
        TwitchStream stream = currentStream(broadcasterId).orElse(null);
        TwitchLive live = TwitchLive.of(streamId, login, displayName, stream, avatar(login));
        try {
            delivery.deliver(channel, live);
        } catch (RuntimeException e) {
            subscriptions.releaseStream(broadcasterId, streamId);
            throw e;
        }
        return true;
    }

    /** Foto del canal para la tarjeta; sin ella si Twitch falla. */
    private String avatar(String login) {
        try {
            return login == null ? null : twitch.findUser(login).map(TwitchUser::profileImageUrl).orElse(null);
        } catch (TwitchRequestFailedException e) {
            return null;
        }
    }

    private Optional<TwitchStream> currentStream(String broadcasterId) {
        try {
            return twitch.currentStream(broadcasterId);
        } catch (TwitchRequestFailedException e) {
            // Se anuncia sin titulo, categoria ni captura.
            return Optional.empty();
        }
    }

    /**
     * Guarda la suscripcion (con su secreto) ANTES de pedirla: Twitch verifica el callback enseguida, a veces antes de
     * que responda. Si falla, queda guardada sin suscripcion y el job la reintenta.
     */
    private TwitchSubscription subscribe(TwitchSubscription withoutSubscription) {
        subscriptions.save(withoutSubscription);
        String id = twitch.subscribeToStreamOnline(withoutSubscription.broadcasterId(), withoutSubscription.secret());
        TwitchSubscription current = subscriptions.find().orElse(withoutSubscription);
        if (id.equals(current.subscriptionId()) && TwitchSubscription.ENABLED.equals(current.status())) {
            // La verificacion llego antes que la respuesta.
            return current;
        }
        TwitchSubscription subscribed = current.withSubscription(id, TwitchSubscription.PENDING, clock.instant());
        subscriptions.save(subscribed);
        return subscribed;
    }

    private void updateStatus(String subscriptionId, String status) {
        subscriptions.find()
                .filter(sub -> sub.subscriptionId() == null || sub.subscriptionId().equals(subscriptionId))
                .ifPresent(sub -> subscriptions.save(sub.withSubscription(subscriptionId, status, clock.instant())));
    }

    private void requireConfigured() {
        if (!twitch.isConfigured()) {
            throw new TwitchNotConfiguredException();
        }
    }

    private void unsubscribeQuietly(String subscriptionId) {
        try {
            twitch.unsubscribe(subscriptionId);
        } catch (RuntimeException ignored) {
            // Una suscripcion huerfana no hace dano: sus avisos no pasan la firma (secreto nuevo).
        }
    }

    private String newSecret() {
        byte[] bytes = new byte[SECRET_BYTES];
        random.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
