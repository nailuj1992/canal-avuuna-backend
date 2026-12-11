package co.com.canalavuuna.api.rest.story;

import tools.jackson.databind.JsonNode;

import java.util.regex.Pattern;

/**
 * Convierte el JSON del editor (ya validado por {@link TiptapDocument}) a Markdown para la exportacion. Cubre todos
 * los nodos que admite el editor; el subrayado no existe en Markdown y se deja como texto normal.
 */
public final class TiptapMarkdown {

    /** Caracteres que Markdown interpretaria como formato. */
    private static final Pattern SPECIAL = Pattern.compile("([\\\\`*_\\[\\]#<>|])");

    private TiptapMarkdown() {
    }

    public static String toMarkdown(JsonNode doc) {
        StringBuilder out = new StringBuilder();
        blocks(doc.path("content"), out, "");
        return out.toString().strip() + "\n";
    }

    private static void blocks(JsonNode nodes, StringBuilder out, String indent) {
        for (JsonNode node : nodes) {
            block(node, out, indent);
        }
    }

    private static void block(JsonNode node, StringBuilder out, String indent) {
        switch (node.path("type").asString("")) {
            case "paragraph" -> out.append(indent).append(inline(node.path("content"))).append("\n\n");
            // En la exportacion "#" es el relato, "##" el libro y "###" el capitulo: H2 y H3 del texto bajan dos.
            case "heading" -> out.append(indent).append("#".repeat(Math.min(6, node.path("attrs").path("level")
                    .asInt(2) + 2))).append(' ').append(inline(node.path("content"))).append("\n\n");
            case "blockquote" -> {
                StringBuilder inner = new StringBuilder();
                blocks(node.path("content"), inner, "");
                for (String line : inner.toString().strip().split("\n", -1)) {
                    out.append(indent).append(line.isEmpty() ? ">" : "> " + line).append('\n');
                }
                out.append('\n');
            }
            case "bulletList", "orderedList" -> {
                boolean ordered = "orderedList".equals(node.path("type").asString());
                int number = node.path("attrs").path("start").asInt(1);
                for (JsonNode item : node.path("content")) {
                    String marker = ordered ? (number++) + ". " : "- ";
                    StringBuilder inner = new StringBuilder();
                    blocks(item.path("content"), inner, "");
                    String[] lines = inner.toString().strip().split("\n", -1);
                    for (int i = 0; i < lines.length; i++) {
                        String pad = i == 0 ? marker : " ".repeat(marker.length());
                        out.append(indent).append(lines[i].isEmpty() ? "" : pad + lines[i]).append('\n');
                    }
                }
                out.append('\n');
            }
            case "horizontalRule" -> out.append(indent).append("* * *\n\n");
            case "image" -> {
                JsonNode attrs = node.path("attrs");
                out.append(indent).append("![").append(escape(attrs.path("alt").asString(""))).append("](")
                        .append(attrs.path("src").asString("")).append(")\n\n");
            }
            default -> {
                // Nodos desconocidos: el validador no los deja entrar; si aparecieran, se omiten.
            }
        }
    }

    private static String inline(JsonNode nodes) {
        StringBuilder out = new StringBuilder();
        for (JsonNode node : nodes) {
            if ("hardBreak".equals(node.path("type").asString())) {
                out.append("  \n");
                continue;
            }
            String text = escape(node.path("text").asString(""));
            if (text.isBlank()) {
                out.append(text);
                continue;
            }
            // Las marcas van pegadas al texto: "**hola** " y no "**hola **", que Markdown no reconoce.
            String lead = text.substring(0, text.length() - text.stripLeading().length());
            String trail = text.substring(text.stripTrailing().length());
            String core = text.strip();
            for (JsonNode mark : node.path("marks")) {
                core = switch (mark.path("type").asString("")) {
                    case "bold" -> "**" + core + "**";
                    case "italic" -> "*" + core + "*";
                    case "strike" -> "~~" + core + "~~";
                    default -> core;
                };
            }
            out.append(lead).append(core).append(trail);
        }
        return out.toString();
    }

    private static String escape(String text) {
        return SPECIAL.matcher(text).replaceAll("\\\\$1");
    }
}
