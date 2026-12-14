package co.com.canalavuuna.storage;

import co.com.canalavuuna.model.backup.SiteSnapshot;
import co.com.canalavuuna.model.backup.gateways.SnapshotEncoder;
import co.com.canalavuuna.model.image.StoryImage;
import co.com.canalavuuna.model.link.SocialLink;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.Story;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

/**
 * Formato del respaldo (version {@value SiteSnapshot#FORMAT_VERSION}): JSON legible, con las mismas columnas de la
 * base de datos y el texto de cada capitulo como JSON de Tiptap (no como cadena), para poder leerlo o restaurarlo a
 * mano. El formato se escribe campo a campo: un cambio en el modelo no lo altera sin querer.
 */
@Component
public class JsonSnapshotEncoder implements SnapshotEncoder {

    private final JsonMapper json = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    @Override
    public byte[] encode(SiteSnapshot snapshot) {
        ObjectNode root = json.createObjectNode();
        root.put("format", "avuuna-backup");
        root.put("formatVersion", SiteSnapshot.FORMAT_VERSION);
        root.put("createdAt", text(snapshot.createdAt()));

        ArrayNode links = root.putArray("links");
        for (SocialLink l : snapshot.links()) {
            links.addObject().put("id", l.getId().toString()).put("platform", l.getPlatform().name())
                    .put("label", l.getLabel()).put("url", l.getUrl()).put("description", l.getDescription())
                    .put("visible", l.isVisible()).put("position", l.getPosition())
                    .put("createdAt", text(l.getCreatedAt())).put("updatedAt", text(l.getUpdatedAt()));
        }
        ArrayNode stories = root.putArray("stories");
        for (Story s : snapshot.stories()) {
            stories.addObject().put("id", s.getId().toString()).put("title", s.getTitle()).put("slug", s.getSlug())
                    .put("description", s.getDescription()).put("position", s.getPosition())
                    .put("createdAt", text(s.getCreatedAt())).put("updatedAt", text(s.getUpdatedAt()));
        }
        ArrayNode books = root.putArray("books");
        for (Book b : snapshot.books()) {
            books.addObject().put("id", b.getId().toString()).put("storyId", b.getStoryId().toString())
                    .put("kind", b.getKind().name()).put("title", b.getTitle()).put("slug", b.getSlug())
                    .put("description", b.getDescription()).put("position", b.getPosition())
                    .put("createdAt", text(b.getCreatedAt())).put("updatedAt", text(b.getUpdatedAt()));
        }
        ArrayNode chapters = root.putArray("chapters");
        for (Chapter c : snapshot.chapters()) {
            ObjectNode node = chapters.addObject().put("id", c.getId().toString())
                    .put("bookId", c.getBookId().toString()).put("title", c.getTitle()).put("slug", c.getSlug())
                    .put("position", c.getPosition()).put("wordCount", c.getWordCount())
                    .put("publishAt", text(c.getPublishAt())).put("version", c.getVersion())
                    .put("createdAt", text(c.getCreatedAt())).put("updatedAt", text(c.getUpdatedAt()));
            try {
                node.set("content", json.readTree(c.getContent()));
            } catch (JacksonException e) {
                node.put("content", c.getContent());
            }
        }
        ArrayNode images = root.putArray("images");
        for (StoryImage i : snapshot.images()) {
            images.addObject().put("id", i.id().toString()).put("path", i.path()).put("url", i.url())
                    .put("contentType", i.contentType()).put("sizeBytes", i.sizeBytes())
                    .put("createdAt", text(i.createdAt()));
        }
        // Clips de Twitch ocultos en el panel (twitch.hidden_clip): lo demas de los clips se recupera sincronizando.
        ArrayNode hiddenClips = root.putArray("hiddenClips");
        snapshot.hiddenClips().forEach(hiddenClips::add);
        return json.writeValueAsString(root).getBytes(StandardCharsets.UTF_8);
    }

    private static String text(Instant instant) {
        return instant == null ? null : instant.toString();
    }
}
