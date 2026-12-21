package co.com.canalavuuna.api.rest.adaptation.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/** Editar una propuesta: titulo y documento del editor, con la {@code editVersion} con la que se abrio. */
public record RevisionRequest(@Size(max = 150) String title, @NotNull JsonNode content, @NotNull Integer editVersion) {
}
