package co.com.canalavuuna.model.sync;

/** Lista de un {@link BlockType#LIST_ITEM}: numerada o con viñetas, nivel (0..8) y numero inicial. */
public record ListInfo(boolean ordered, int level, Integer start) {
}
