package co.com.canalavuuna.api.rest.adaptation;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.model.adaptation.GenerationStatus;
import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.usecase.adaptation.ReadAiHistoryUseCase;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/**
 * Historial de todas las generaciones con IA (capitulos y titulos): solo administrador (SecurityConfig,
 * {@code /api/admin/**}). {@code from}/{@code to}: instantes ISO-8601 (por defecto, los ultimos 30 dias);
 * {@code status}: SUCCEEDED, FAILED, QUEUED o RUNNING; {@code model}: el modelo que respondio.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminAiHistoryController {

    private final ReadAiHistoryUseCase history;

    public AdminAiHistoryController(ReadAiHistoryUseCase history) {
        this.history = history;
    }

    @GetMapping("/adaptation-history")
    public ResponseEntity<ResponseBuilder> history(@RequestParam(name = "from", required = false) String from,
                                                   @RequestParam(name = "to", required = false) String to,
                                                   @RequestParam(name = "status", required = false) String status,
                                                   @RequestParam(name = "model", required = false) String model) {
        return ResponseBuilder.success(history.history(instant(from), instant(to), status(status), model),
                MessagesEnum.AI_HISTORY_FETCHED);
    }

    private static Instant instant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value.strip());
        } catch (DateTimeParseException e) {
            throw AdaptationException.invalid("from and to must be ISO-8601 instants");
        }
    }

    private static GenerationStatus status(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return GenerationStatus.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw AdaptationException.invalid("unknown status");
        }
    }
}
