package co.com.canalavuuna.model.image.gateways;

import co.com.canalavuuna.model.image.StoryImage;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface StoryImageRepository {

    StoryImage save(StoryImage image);

    /**
     * Registra una imagen cuya ruta depende de su contenido; si esa ruta ya esta registrada (otra sincronizacion la
     * subio al mismo tiempo) no hace nada.
     */
    default void saveIfAbsent(StoryImage image) {
        save(image);
    }

    List<StoryImage> findAll();

    /** Las ya subidas con alguna de esas huellas, por huella (la mas antigua si hay varias). */
    Map<String, StoryImage> findBySha256(Collection<String> sha256);
}
