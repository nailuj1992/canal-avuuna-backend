package co.com.canalavuuna.model.link;

import co.com.canalavuuna.model.link.exceptions.InvalidLinkException;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * Datos editables de un enlace, ya validados. La URL se muestra en la pagina publica como {@code href}, asi que solo se
 * acepta {@code https} con host: nada de {@code javascript:}, {@code data:} ni {@code http} sin cifrar.
 */
public record LinkDraft(Platform platform, String label, String url, String description, boolean visible) {

    public static final int MAX_LABEL = 60;
    public static final int MAX_URL = 500;
    public static final int MAX_DESCRIPTION = 160;

    public LinkDraft {
        if (platform == null) {
            throw new InvalidLinkException("platform is required");
        }
        label = label == null ? "" : label.strip();
        if (label.isEmpty() || label.length() > MAX_LABEL) {
            throw new InvalidLinkException("label must have between 1 and " + MAX_LABEL + " characters");
        }
        url = url == null ? "" : url.strip();
        if (url.isEmpty() || url.length() > MAX_URL || !isHttpsUrl(url)) {
            throw new InvalidLinkException("url must be an https address of up to " + MAX_URL + " characters");
        }
        description = description == null || description.isBlank() ? null : description.strip();
        if (description != null && description.length() > MAX_DESCRIPTION) {
            throw new InvalidLinkException("description must have at most " + MAX_DESCRIPTION + " characters");
        }
    }

    private static boolean isHttpsUrl(String value) {
        try {
            URI uri = new URI(value);
            return uri.getScheme() != null && "https".equals(uri.getScheme().toLowerCase(Locale.ROOT))
                    && uri.getHost() != null && !uri.getHost().isBlank() && uri.getUserInfo() == null;
        } catch (URISyntaxException e) {
            return false;
        }
    }
}
