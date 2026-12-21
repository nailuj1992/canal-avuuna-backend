package co.com.canalavuuna.api.rest.adaptation.dto;

import java.util.UUID;

/** Borrador manual a partir de una version (null = la vigente o una copia del original). */
public record DraftRequest(UUID baseRevisionId) {
}
