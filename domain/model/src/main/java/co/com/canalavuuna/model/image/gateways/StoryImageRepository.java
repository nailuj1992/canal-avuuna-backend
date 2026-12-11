package co.com.canalavuuna.model.image.gateways;

import co.com.canalavuuna.model.image.StoryImage;

import java.util.List;

public interface StoryImageRepository {

    StoryImage save(StoryImage image);

    List<StoryImage> findAll();
}
