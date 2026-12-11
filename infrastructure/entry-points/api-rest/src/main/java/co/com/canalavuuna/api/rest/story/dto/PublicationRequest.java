package co.com.canalavuuna.api.rest.story.dto;

import co.com.canalavuuna.usecase.story.ManageChaptersUseCase;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

/** {@code mode}: DRAFT (despublicar), NOW o SCHEDULE (con {@code publishAt} futuro, en UTC). */
public record PublicationRequest(@NotNull ManageChaptersUseCase.PublicationMode mode, Instant publishAt) {
}
