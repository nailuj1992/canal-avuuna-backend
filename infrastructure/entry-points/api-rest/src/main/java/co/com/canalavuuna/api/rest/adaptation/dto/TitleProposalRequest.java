package co.com.canalavuuna.api.rest.adaptation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Propuesta de titulo y descripcion traducidos, escrita o corregida a mano. */
public record TitleProposalRequest(@NotBlank @Size(max = 150) String title, @Size(max = 1000) String description,
                                   @NotNull Integer lockVersion) {
}
