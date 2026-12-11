package co.com.canalavuuna.youtube;

import co.com.canalavuuna.model.youtube.gateways.ShortsDetector;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Un Short se abre en {@code youtube.com/shorts/{id}}; un video normal en esa ruta redirige a {@code /watch}. Se pide
 * solo la cabecera (HEAD) y sin seguir redirecciones. Cualquier otra respuesta (p. ej. la pagina de consentimiento de
 * cookies en la UE) se trata como "no se sabe".
 */
@Component
public class YoutubeWebShortsDetector implements ShortsDetector {

    private static final Pattern VIDEO_ID = Pattern.compile("[A-Za-z0-9_-]{11}");

    private final YoutubeProperties properties;
    private final HttpClient http;

    public YoutubeWebShortsDetector(YoutubeProperties properties) {
        this.properties = properties;
        this.http = HttpClient.newBuilder()
                .connectTimeout(properties.timeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public Optional<Boolean> isShort(String videoId) {
        if (videoId == null || !VIDEO_ID.matcher(videoId).matches()) {
            return Optional.empty();
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(properties.webBaseUrl() + "/shorts/" + videoId))
                .timeout(properties.timeout())
                .method("HEAD", HttpRequest.BodyPublishers.noBody())
                .build();
        try {
            HttpResponse<Void> response = http.send(request, HttpResponse.BodyHandlers.discarding());
            return interpret(response.statusCode(), response.headers().firstValue("Location").orElse(""));
        } catch (IOException e) {
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    static Optional<Boolean> interpret(int status, String location) {
        if (status == 200) {
            return Optional.of(true);
        }
        if (status >= 300 && status < 400 && location.contains("/watch")) {
            return Optional.of(false);
        }
        return Optional.empty();
    }
}
