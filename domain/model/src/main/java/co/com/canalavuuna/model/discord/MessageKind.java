package co.com.canalavuuna.model.discord;

import java.util.List;
import java.util.Map;

/**
 * Cada tipo de anuncio, con el canal al que va, las variables que admite su plantilla, el texto por defecto y datos de
 * ejemplo (para la vista previa y el mensaje de prueba). Las plantillas llevan {@code {enlace}} (lo que Discord
 * despliega con la vista previa), salvo la de directos: ver {@link #linkRequired()}.
 */
public enum MessageKind {

    CHAPTER(DiscordPurpose.CHAPTERS, List.of("relato", "libro", "capitulo", "enlace"),
            "📖 Nuevo capítulo de **{relato}** · {libro}\n## {capitulo}\n{enlace}",
            Map.of("relato", "El Legado de la Luz", "libro", "Libro uno", "capitulo", "El despertar",
                    "enlace", "https://canal-avuuna.vercel.app/relatos")),
    /**
     * Varios capitulos del mismo libro que salen a la vez: un solo mensaje. La linea con {@code {capitulos}} se repite
     * por cada capitulo; {@code {enlace}} lleva al primero (en orden de lectura).
     */
    CHAPTER_BATCH(DiscordPurpose.CHAPTERS, List.of("relato", "libro", "cantidad", "capitulos", "enlace"),
            "📖 {cantidad} capítulos nuevos de **{relato}** · {libro}\n- {capitulos}\n{enlace}",
            Map.of("relato", "El Legado de la Luz", "libro", "Libro uno", "cantidad", "3",
                    "capitulos", "El despertar\nLa caída\nEl regreso",
                    "enlace", "https://canal-avuuna.vercel.app/relatos")),
    VIDEO(DiscordPurpose.YOUTUBE, List.of("titulo", "enlace"),
            "📺 ¡Nuevo video!\n## {titulo}\n{enlace}",
            Map.of("titulo", "Título de ejemplo", "enlace", "https://www.youtube.com/@avuuna")),
    SHORT(DiscordPurpose.YOUTUBE, List.of("titulo", "enlace"),
            "📱 Nuevo Short: **{titulo}**\n{enlace}",
            Map.of("titulo", "Short de ejemplo", "enlace", "https://www.youtube.com/@avuuna/shorts")),
    PREMIERE(DiscordPurpose.YOUTUBE, List.of("titulo", "enlace"),
            "🎬 ¡El estreno ya empezó!\n## {titulo}\n{enlace}",
            Map.of("titulo", "Estreno de ejemplo", "enlace", "https://www.youtube.com/@avuuna")),
    LIVE(DiscordPurpose.LIVE, List.of("canal", "titulo", "juego", "enlace"),
            "🔴 ¡**{canal}** está en directo!",
            Map.of("canal", "Náiluj", "titulo", "Directo de ejemplo", "juego", "Just Chatting",
                    "enlace", "https://www.twitch.tv/"));

    public static final String LINK = "enlace";
    /** Variable de lista: su valor trae un elemento por linea y la linea que la usa se repite por cada uno. */
    public static final String CHAPTER_LIST = "capitulos";

    private final DiscordPurpose purpose;
    private final List<String> variables;
    private final String defaultText;
    private final Map<String, String> sample;

    MessageKind(DiscordPurpose purpose, List<String> variables, String defaultText, Map<String, String> sample) {
        this.purpose = purpose;
        this.variables = variables;
        this.defaultText = defaultText;
        this.sample = sample;
    }

    public DiscordPurpose purpose() {
        return purpose;
    }

    public List<String> variables() {
        return variables;
    }

    public String defaultText() {
        return defaultText;
    }

    public Map<String, String> sample() {
        return sample;
    }

    /** Si la variable es de lista (ver {@link #CHAPTER_LIST}). */
    public boolean isList(String variable) {
        return this == CHAPTER_BATCH && CHAPTER_LIST.equals(variable);
    }

    /**
     * Si el texto debe llevar {@code {enlace}}: es lo que Discord despliega con la vista previa. Los directos no: su
     * tarjeta ya enlaza al canal y trae el boton "Ver directo" (con el enlace en el texto, Discord añadiria otra
     * vista previa).
     */
    public boolean linkRequired() {
        return this != LIVE;
    }
}
