package co.com.canalavuuna.model.sync;

import java.util.List;
import java.util.Set;

/** Un capitulo convertido al formato del editor. */
public record RenderedContent(String json, int wordCount, String plainText, Set<String> imageSources,
                              List<SyncNotice> notices) {
}
