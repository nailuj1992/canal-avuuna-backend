package co.com.canalavuuna.api.rest.story.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record OrderRequest(@NotNull @Size(max = 500) List<@NotNull UUID> ids) {
}
