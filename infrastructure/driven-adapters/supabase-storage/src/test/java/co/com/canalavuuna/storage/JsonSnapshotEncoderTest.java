package co.com.canalavuuna.storage;

import co.com.canalavuuna.model.backup.SiteSnapshot;
import co.com.canalavuuna.model.story.Chapter;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JsonSnapshotEncoderTest {

    @Test
    void writesChapterTextAsJsonNotAsAString() {
        Chapter chapter = Chapter.builder().id(UUID.randomUUID()).bookId(UUID.randomUUID()).title("Uno").slug("uno")
                .content("{\"type\":\"doc\",\"content\":[]}").version(1)
                .createdAt(Instant.EPOCH).updatedAt(Instant.EPOCH).build();
        SiteSnapshot snapshot = new SiteSnapshot(Instant.parse("2026-12-11T08:00:00Z"), List.of(), List.of(),
                List.of(), List.of(chapter), List.of(), List.of("FunnyClip-abc"));

        JsonNode root = JsonMapper.builder().build().readTree(new JsonSnapshotEncoder().encode(snapshot));

        assertThat(root.path("format").asString()).isEqualTo("avuuna-backup");
        assertThat(root.path("formatVersion").asInt()).isEqualTo(1);
        assertThat(root.path("chapters").get(0).path("content").path("type").asString()).isEqualTo("doc");
        assertThat(root.path("chapters").get(0).path("publishAt").isNull()).isTrue();
        assertThat(root.path("hiddenClips").get(0).asString()).isEqualTo("FunnyClip-abc");
    }
}
