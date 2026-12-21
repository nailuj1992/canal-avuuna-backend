package co.com.canalavuuna.api.rest.adaptation.dto;

import co.com.canalavuuna.model.adaptation.GlossaryTreatment;
import jakarta.validation.constraints.Size;

public record GlossaryTermRequest(@Size(max = 10) String locale, @Size(max = 120) String sourceTerm,
                                  @Size(max = 120) String targetTerm, GlossaryTreatment treatment,
                                  @Size(max = 500) String notes, Boolean active) {
}
