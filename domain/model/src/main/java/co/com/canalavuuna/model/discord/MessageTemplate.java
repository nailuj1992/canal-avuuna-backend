package co.com.canalavuuna.model.discord;

import co.com.canalavuuna.model.discord.exceptions.InvalidDiscordRoleException;
import co.com.canalavuuna.model.discord.exceptions.InvalidMessageTemplateException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * El texto de un tipo de anuncio, editable desde el panel, y a quien menciona.
 *
 * <p>El texto es markdown de Discord escrito por el administrador; los valores de las variables (titulos, etc.) se
 * escapan para que se vean tal cual. Ninguna mencion escrita en el texto o en un titulo notifica a nadie: solo la que
 * se elige en {@code mention}.
 */
public record MessageTemplate(MessageKind kind, String text, Mention mention, String roleId) {

    /** Discord admite 2000; se deja sitio para los valores de las variables (el resultado se recorta a 2000). */
    public static final int MAX_TEXT = 1800;
    public static final int MAX_MESSAGE = 2000;
    private static final Pattern VARIABLE = Pattern.compile("\\{([A-Za-z_]+)}");
    private static final Pattern SNOWFLAKE = Pattern.compile("^\\d{1,20}$");
    /** Markdown de Discord y "<" (menciones como {@code <@&id>}): en un valor se ven tal cual. */
    private static final Pattern MARKDOWN = Pattern.compile("([\\\\*_~`|>\\[\\]()#<-])");

    public MessageTemplate {
        if (kind == null) {
            throw new IllegalArgumentException("Message template without kind");
        }
        text = text == null ? "" : text.replace("\r\n", "\n").strip();
        if (text.isEmpty() || text.length() > MAX_TEXT
                || (kind.linkRequired() && !text.contains("{" + MessageKind.LINK + "}"))) {
            throw new InvalidMessageTemplateException();
        }
        Matcher matcher = VARIABLE.matcher(text);
        while (matcher.find()) {
            if (!kind.variables().contains(matcher.group(1))) {
                throw new InvalidMessageTemplateException();
            }
        }
        mention = mention == null ? Mention.NONE : mention;
        roleId = roleId == null || roleId.isBlank() ? null : roleId.strip();
        if (mention == Mention.ROLE && (roleId == null || !SNOWFLAKE.matcher(roleId).matches())) {
            throw new InvalidDiscordRoleException();
        }
        if (mention != Mention.ROLE) {
            roleId = null;
        }
    }

    public static MessageTemplate defaultFor(MessageKind kind) {
        return new MessageTemplate(kind, kind.defaultText(), Mention.NONE, null);
    }

    public boolean usesDefaultText() {
        return text.equals(kind.defaultText());
    }

    /**
     * El mensaje con los valores de las variables. Si se pasa de lo que admite Discord y el tipo lleva lista, se
     * muestran menos elementos y el ultimo dice cuantos faltan ("… y 4 más"), para no cortar el enlace del final.
     */
    public DiscordMessage render(Map<String, String> values) {
        List<String> items = listItems(values);
        int shown = items.size();
        String content = compose(values, items, shown);
        while (content.length() > MAX_MESSAGE && shown > 1) {
            shown--;
            content = compose(values, items, shown);
        }
        if (content.length() > MAX_MESSAGE) {
            content = content.substring(0, MAX_MESSAGE);
        }
        return new DiscordMessage(content, mention, roleId);
    }

    private List<String> listItems(Map<String, String> values) {
        String raw = kind.isList(MessageKind.CHAPTER_LIST) ? values.get(MessageKind.CHAPTER_LIST) : null;
        return raw == null ? List.of() : raw.lines().map(String::strip).filter(item -> !item.isEmpty()).toList();
    }

    private String compose(Map<String, String> values, List<String> items, int shown) {
        List<String> list = new ArrayList<>(items.subList(0, shown));
        if (shown < items.size()) {
            list.add("… y " + (items.size() - shown) + " más");
        }
        List<String> lines = new ArrayList<>();
        for (String line : text.split("\n", -1)) {
            if (list.isEmpty() || !line.contains("{" + MessageKind.CHAPTER_LIST + "}")) {
                addLine(lines, renderLine(line, values));
            } else {
                Map<String, String> each = new HashMap<>(values);
                for (String item : list) {
                    each.put(MessageKind.CHAPTER_LIST, item);
                    addLine(lines, renderLine(line, each));
                }
            }
        }
        return prefix() + String.join("\n", lines).strip();
    }

    private static void addLine(List<String> lines, String rendered) {
        if (rendered != null) {
            lines.add(rendered);
        }
    }

    /**
     * null = la linea se omite: tenia una variable vacia y, sin ella, no le queda texto (p. ej. "🎮 {juego}" en un
     * directo sin categoria).
     */
    private static String renderLine(String line, Map<String, String> values) {
        Matcher matcher = VARIABLE.matcher(line);
        StringBuilder out = new StringBuilder();
        boolean hadEmpty = false;
        while (matcher.find()) {
            String value = values.getOrDefault(matcher.group(1), "");
            value = value == null ? "" : value.strip();
            hadEmpty |= value.isEmpty();
            String safe = matcher.group(1).equals(MessageKind.LINK) ? value : escape(value);
            matcher.appendReplacement(out, Matcher.quoteReplacement(safe));
        }
        matcher.appendTail(out);
        if (hadEmpty && VARIABLE.matcher(line).replaceAll("").codePoints().noneMatch(Character::isLetterOrDigit)) {
            return null;
        }
        return out.toString();
    }

    private String prefix() {
        return switch (mention) {
            case ROLE -> "<@&" + roleId + "> ";
            case EVERYONE -> "@everyone ";
            case HERE -> "@here ";
            case NONE -> "";
        };
    }

    static String escape(String value) {
        return MARKDOWN.matcher(value).replaceAll("\\\\$1").replace("\n", " ");
    }
}
