package co.com.canalavuuna.model.discord.gateways;

import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.DiscordMessage;
import co.com.canalavuuna.model.discord.DiscordPurpose;

import java.time.Instant;

/**
 * La API de Discord. Las llamadas que fallan lanzan {@code DiscordRequestFailedException}, sin el token del webhook ni
 * el secreto de la aplicacion en el mensaje.
 */
public interface DiscordClient {

    /** Hay aplicacion de Discord configurada (client id y secret): sin ella no se puede conectar un canal. */
    boolean isConfigured();

    /** A donde enviar al administrador para que elija servidor y canal. {@code state} vuelve tal cual al callback. */
    String authorizationUrl(String state);

    /** Canjea el {@code code} del callback por el webhook que Discord creo en el canal elegido. */
    DiscordChannel connect(String code, DiscordPurpose purpose, Instant now);

    /**
     * Publica el mensaje en el canal. Con {@code notify} false (mensajes de prueba) la mencion se ve pero no notifica
     * a nadie.
     */
    void send(DiscordChannel channel, DiscordMessage message, boolean notify);

    /** Borra el webhook en Discord (al desconectar). Si ya no existe, no falla. */
    void deleteWebhook(DiscordChannel channel);
}
