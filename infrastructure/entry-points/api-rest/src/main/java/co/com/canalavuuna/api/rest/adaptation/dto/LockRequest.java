package co.com.canalavuuna.api.rest.adaptation.dto;

import jakarta.validation.constraints.NotNull;

/** Publicar o retirar: la {@code lockVersion} de la adaptacion con la que se abrio. */
public record LockRequest(@NotNull Integer lockVersion) {
}
