package co.com.canalavuuna.model.adaptation;

/** Un titulo y su descripcion (opcional). */
public record MetadataText(String title, String description) {

    public MetadataText {
        title = title == null ? "" : title.strip();
        description = description == null || description.isBlank() ? null : description.strip();
    }

    /** Lo traducido tiene descripcion solo si el original la tiene. */
    public boolean sameAs(MetadataText other) {
        return other != null && title.equals(other.title)
                && java.util.Objects.equals(description, other.description);
    }
}
