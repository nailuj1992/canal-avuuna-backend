package co.com.canalavuuna.api.rest.adaptation.dto;

/** Pedir otra propuesta para una adaptacion existente. */
public record RegenerateRequest(Boolean reuseUnchanged) {

    public boolean reuse() {
        return reuseUnchanged == null || reuseUnchanged;
    }
}
