package co.com.canalavuuna.usecase.sync;

import co.com.canalavuuna.model.image.ImageFormat;
import co.com.canalavuuna.model.image.StoryImage;
import co.com.canalavuuna.model.image.gateways.ImageStorage;
import co.com.canalavuuna.model.image.gateways.StoryImageRepository;
import co.com.canalavuuna.model.shared.gateways.IdGenerator;
import co.com.canalavuuna.model.sync.StagedImage;

import java.time.Instant;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Donde queda cada imagen del documento: si ya se subio una igual (misma huella) se reutiliza su URL; si no, se subira
 * al aplicar en {@code chapters/sync/<huella>.<ext>}, una ruta que depende solo del contenido.
 */
public final class SyncImages {

    static final String FOLDER = "chapters/sync/";

    private final ImageStorage storage;
    private final StoryImageRepository images;
    private final IdGenerator ids;

    public SyncImages(ImageStorage storage, StoryImageRepository images, IdGenerator ids) {
        this.storage = storage;
        this.images = images;
        this.ids = ids;
    }

    /**
     * Sube una imagen planeada (si ya existe con la misma ruta no se duplica) y la registra. La ruta depende solo del
     * contenido, asi que reintentar es seguro.
     */
    void upload(Planned image, StagedImage staged, Instant now) {
        String url = storage.storeIfAbsent(image.path(), staged.data(), staged.contentType());
        if (!url.equals(image.url())) {
            throw new IllegalStateException("unexpected image address");
        }
        images.saveIfAbsent(new StoryImage(ids.newId(), image.path(), url, staged.contentType(),
                staged.data().length, now, image.sha256()));
    }

    /** null si no hay almacenamiento configurado: las imagenes no se pueden usar. */
    String prefix() {
        return storage.isConfigured() ? storage.publicUrlPrefix() : null;
    }

    /** Imagen planeada para cada huella recibida (vacio sin almacenamiento). */
    Map<String, Planned> plan(Map<String, String> stagedTypes) {
        String prefix = prefix();
        Map<String, Planned> result = new HashMap<>();
        if (prefix == null || stagedTypes.isEmpty()) {
            return result;
        }
        Map<String, StoryImage> existing = images.findBySha256(stagedTypes.keySet());
        stagedTypes.forEach((sha, type) -> {
            StoryImage found = existing.get(sha);
            if (found != null) {
                result.put(sha, new Planned(sha, found.url(), found.path(), type, true));
            } else {
                ImageFormat format = Arrays.stream(ImageFormat.values()).filter(f -> f.contentType().equals(type))
                        .findFirst().orElse(null);
                if (format != null) {
                    String path = FOLDER + sha + "." + format.extension();
                    result.put(sha, new Planned(sha, prefix + path, path, type, false));
                }
            }
        });
        return result;
    }

    /** {@code uploaded}: ya esta en el almacenamiento y registrada. */
    record Planned(String sha256, String url, String path, String contentType, boolean uploaded) {
    }
}
