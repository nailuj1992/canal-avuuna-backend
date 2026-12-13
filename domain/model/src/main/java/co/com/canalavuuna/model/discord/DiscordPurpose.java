package co.com.canalavuuna.model.discord;

/** Cada canal de Discord que se conecta desde el panel (pueden ser el mismo canal o distintos). */
public enum DiscordPurpose {
    /** Capitulos de los relatos, al publicarse. */
    CHAPTERS,
    /** YouTube: videos, Shorts y estrenos (al empezar). */
    YOUTUBE,
    /** Directos en Twitch, al empezar. */
    LIVE
}
