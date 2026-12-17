package co.com.canalavuuna.persistence.image;

import co.com.canalavuuna.model.image.StoryImage;
import co.com.canalavuuna.model.image.gateways.StoryImageRepository;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
public class StoryImageRepositoryAdapter implements StoryImageRepository {

    private final StoryImageJpaRepository jpa;
    private final JdbcClient jdbc;

    public StoryImageRepositoryAdapter(StoryImageJpaRepository jpa, JdbcClient jdbc) {
        this.jpa = jpa;
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void saveIfAbsent(StoryImage image) {
        jdbc.sql("INSERT INTO stories.image (id, storage_path, public_url, content_type, size_bytes, created_at, sha256) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT (storage_path) DO NOTHING")
                .params(image.id(), image.path(), image.url(), image.contentType(), image.sizeBytes(),
                        Timestamp.from(image.createdAt()), image.sha256())
                .update();
    }

    @Override
    @Transactional
    public StoryImage save(StoryImage image) {
        StoryImageEntity e = new StoryImageEntity();
        e.setId(image.id());
        e.setStoragePath(image.path());
        e.setPublicUrl(image.url());
        e.setContentType(image.contentType());
        e.setSizeBytes(image.sizeBytes());
        e.setCreatedAt(image.createdAt());
        e.setSha256(image.sha256());
        jpa.save(e);
        return image;
    }

    @Override
    @Transactional(readOnly = true)
    public List<StoryImage> findAll() {
        return jpa.findAll(Sort.by("createdAt")).stream()
                .map(StoryImageRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, StoryImage> findBySha256(Collection<String> sha256) {
        Map<String, StoryImage> result = new HashMap<>();
        if (sha256.isEmpty()) {
            return result;
        }
        for (StoryImageEntity e : jpa.findBySha256InOrderByCreatedAtAsc(sha256)) {
            result.putIfAbsent(e.getSha256(), toDomain(e));
        }
        return result;
    }

    private static StoryImage toDomain(StoryImageEntity e) {
        return new StoryImage(e.getId(), e.getStoragePath(), e.getPublicUrl(), e.getContentType(), e.getSizeBytes(),
                e.getCreatedAt(), e.getSha256());
    }
}
