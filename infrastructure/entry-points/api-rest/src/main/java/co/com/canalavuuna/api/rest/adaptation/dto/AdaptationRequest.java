package co.com.canalavuuna.api.rest.adaptation.dto;

import jakarta.validation.constraints.Size;

/** Pedir una adaptacion. {@code reuseUnchanged}: reutilizar lo ya adaptado de los parrafos sin cambios (si, por defecto). */
public record AdaptationRequest(@Size(max = 10) String locale, Boolean reuseUnchanged) {

    public boolean reuse() {
        return reuseUnchanged == null || reuseUnchanged;
    }
}
