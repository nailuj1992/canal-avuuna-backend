package co.com.canalavuuna.api.rest.adaptation.dto;

import jakarta.validation.constraints.NotNull;

/** Aprobar o descartar: las versiones con las que se abrio (de la propuesta y de la adaptacion). */
public record ReviewRequest(@NotNull Integer editVersion, Integer lockVersion) {
}
