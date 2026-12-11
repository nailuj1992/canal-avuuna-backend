package co.com.canalavuuna.model.shared.gateways;

import java.util.UUID;

/** Genera los identificadores de las entidades (UUIDv7: ordenables por fecha de creacion). */
public interface IdGenerator {

    UUID newId();
}
