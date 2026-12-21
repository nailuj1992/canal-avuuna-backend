package co.com.canalavuuna.model.adaptation.gateways;

import co.com.canalavuuna.model.adaptation.StyleGuide;

import java.util.Optional;

public interface StyleGuideRepository {

    Optional<StyleGuide> find(String targetLocale);

    /** Guarda con {@code version + 1} solo si la guardada sigue siendo {@code expectedVersion} (0 = no existia). */
    boolean save(StyleGuide guide, int expectedVersion);
}
