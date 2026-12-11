package co.com.canalavuuna.persistence.shared;

import co.com.canalavuuna.model.shared.gateways.IdGenerator;
import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Genera UUIDv7 (ordenados por tiempo) en la aplicacion. Ojo: los caracteres <b>iniciales</b> codifican la fecha; si
 * algun dia se deriva un codigo corto de un id, usar los finales.
 */
@Component
public class UuidV7Generator implements IdGenerator {

    @Override
    public UUID newId() {
        return UuidCreator.getTimeOrderedEpoch();
    }
}
