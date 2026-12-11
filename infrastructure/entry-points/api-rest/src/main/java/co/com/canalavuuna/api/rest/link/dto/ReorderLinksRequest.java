package co.com.canalavuuna.api.rest.link.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** El orden nuevo: los ids de todos los enlaces, del primero al ultimo. */
public record ReorderLinksRequest(@NotNull @Size(max = 200) List<@NotNull UUID> ids) {
}
