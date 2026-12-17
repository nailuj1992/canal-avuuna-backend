package co.com.canalavuuna.persistence.image;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "stories", name = "image")
@Getter
@Setter
@NoArgsConstructor
public class StoryImageEntity {

    @Id
    private UUID id;

    @Column(name = "storage_path", nullable = false, length = 300, unique = true)
    private String storagePath;

    @Column(name = "public_url", nullable = false, length = 600)
    private String publicUrl;

    @Column(name = "content_type", nullable = false, length = 40)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Huella del archivo (hex); null en las anteriores a la sincronizacion de documentos. */
    @Column(name = "sha256", length = 64)
    private String sha256;
}
