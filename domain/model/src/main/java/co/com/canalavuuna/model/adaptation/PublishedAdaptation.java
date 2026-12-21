package co.com.canalavuuna.model.adaptation;

import java.time.Instant;

/** Adaptacion publicada de un capitulo, para los lectores. {@code outdated}: el original cambio despues. */
public record PublishedAdaptation(String locale, String title, String content, int wordCount, int sourceVersion,
                                  boolean outdated, Instant publishedAt, Instant updatedAt) {
}
