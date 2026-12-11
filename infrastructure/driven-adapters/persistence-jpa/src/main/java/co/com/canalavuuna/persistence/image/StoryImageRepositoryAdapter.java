package co.com.canalavuuna.persistence.image;

import co.com.canalavuuna.model.image.StoryImage;
import co.com.canalavuuna.model.image.gateways.StoryImageRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public class StoryImageRepositoryAdapter implements StoryImageRepository {

    private final StoryImageJpaRepository jpa;

    public StoryImageRepositoryAdapter(StoryImageJpaRepository jpa) {
        this.jpa = jpa;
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
        jpa.save(e);
        return image;
    }

    @Override
    @Transactional(readOnly = true)
    public List<StoryImage> findAll() {
        return jpa.findAll(Sort.by("createdAt")).stream()
                .map(e -> new StoryImage(e.getId(), e.getStoragePath(), e.getPublicUrl(), e.getContentType(),
                        e.getSizeBytes(), e.getCreatedAt()))
                .toList();
    }
}
