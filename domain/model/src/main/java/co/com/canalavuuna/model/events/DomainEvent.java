package co.com.canalavuuna.model.events;

import java.time.Instant;

public interface DomainEvent {

    Instant occurredOn();
}
