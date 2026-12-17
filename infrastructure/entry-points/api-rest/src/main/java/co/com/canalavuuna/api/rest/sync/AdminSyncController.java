package co.com.canalavuuna.api.rest.sync;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.model.sync.ChapterComparison;
import co.com.canalavuuna.model.sync.ManuscriptBlock;
import co.com.canalavuuna.model.sync.SourceKind;
import co.com.canalavuuna.model.sync.StructureOverride;
import co.com.canalavuuna.model.sync.SyncAnalysis;
import co.com.canalavuuna.model.sync.SyncDecision;
import co.com.canalavuuna.model.sync.SyncReport;
import co.com.canalavuuna.model.sync.SyncSession;
import co.com.canalavuuna.model.sync.SyncSource;
import co.com.canalavuuna.model.sync.SyncView;
import co.com.canalavuuna.model.sync.exceptions.SyncException;
import co.com.canalavuuna.usecase.sync.AnalyzeManuscriptUseCase;
import co.com.canalavuuna.usecase.sync.ApplyManuscriptSyncUseCase;
import co.com.canalavuuna.usecase.sync.ManageSyncSessionsUseCase;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Sincronizacion de un relato con un documento (solo administrador). El navegador extrae el documento y lo envia por
 * partes; el back lo valida de nuevo, lo analiza y solo cambia los relatos al aplicar, con lo que el administrador
 * reviso y decidio. Los limites de tamaño de cada peticion los pone {@link SyncRequestLimitFilter}.
 */
@RestController
@RequestMapping("/api/admin/sync")
public class AdminSyncController {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ManageSyncSessionsUseCase sessions;
    private final AnalyzeManuscriptUseCase analyze;
    private final ApplyManuscriptSyncUseCase apply;

    public AdminSyncController(ManageSyncSessionsUseCase sessions, AnalyzeManuscriptUseCase analyze,
                               ApplyManuscriptSyncUseCase apply) {
        this.sessions = sessions;
        this.analyze = analyze;
        this.apply = apply;
    }

    public record CreateSyncRequest(UUID storyId, String newStoryTitle, String fileName, SourceKind format,
                                    long fileSize, String fileSha256, String extractorVersion) {
    }

    public record ChunkRequest(int firstSeq, List<ManuscriptBlock> blocks) {
    }

    public record AnalyzeRequest(List<StructureOverride> overrides) {
    }

    /**
     * @param applyDocumentOrder aceptar o rechazar el orden del documento (null = sin cambio)
     */
    public record DecisionsRequest(List<SyncDecision> decisions, Boolean applyDocumentOrder) {
    }

    public record SessionResponse(UUID id, UUID storyId, String newStoryTitle, String fileName, SourceKind format,
                                  long fileSize, String fileSha256, String extractorVersion, String status,
                                  int blockCount, int nextChunk, int imageCount, long imageBytes,
                                  boolean applyDocumentOrder, Instant createdAt, Instant updatedAt,
                                  Instant expiresAt) {
        static SessionResponse from(SyncSession s) {
            SyncSource source = s.getSource();
            return new SessionResponse(s.getId(), s.getStoryId(), s.getNewStoryTitle(), source.name(), source.kind(),
                    source.size(), source.sha256(), source.extractorVersion(), s.getStatus().name(),
                    s.getBlockCount(), s.getNextChunk(), s.getImageCount(), s.getImageBytes(), s.isApplyOrder(),
                    s.getCreatedAt(), s.getUpdatedAt(), s.getExpiresAt());
        }
    }

    public record SyncResponse(SessionResponse session, SyncAnalysis analysis, SyncReport report) {
        static SyncResponse from(SyncView view) {
            return new SyncResponse(SessionResponse.from(view.session()), view.analysis(), view.report());
        }
    }

    public record ComparisonResponse(String itemKey, String title, JsonNode incoming, String currentTitle,
                                     JsonNode current) {
        static ComparisonResponse from(ChapterComparison c) {
            return new ComparisonResponse(c.itemKey(), c.title(), parse(c.incoming()), c.currentTitle(),
                    parse(c.current()));
        }

        private static JsonNode parse(String json) {
            return json == null ? null : JSON.readTree(json);
        }
    }

    @GetMapping("/limits")
    public ResponseEntity<ResponseBuilder> limits() {
        return ResponseBuilder.success(sessions.limits(), MessagesEnum.SYNC_FETCHED);
    }

    @GetMapping("/sessions")
    public ResponseEntity<ResponseBuilder> recent() {
        return ResponseBuilder.success(sessions.recent().stream().map(SessionResponse::from).toList(),
                MessagesEnum.SYNC_FETCHED);
    }

    /** Historial: las sincronizaciones aplicadas (de un relato, o de cualquiera), con el resumen de su informe. */
    @GetMapping("/history")
    public ResponseEntity<ResponseBuilder> history(@RequestParam(name = "storyId", required = false) UUID storyId) {
        return ResponseBuilder.success(sessions.history(storyId).stream().map(SyncResponse::from).toList(),
                MessagesEnum.SYNC_FETCHED);
    }

    @PostMapping("/sessions")
    public ResponseEntity<ResponseBuilder> create(@RequestBody CreateSyncRequest request) {
        if (request == null) {
            throw SyncException.invalidManuscript("missing request");
        }
        if ((request.storyId() == null) == (request.newStoryTitle() == null || request.newStoryTitle().isBlank())) {
            throw SyncException.invalidManuscript("choose an existing story or a new title");
        }
        SyncSource source = new SyncSource(request.fileName(), request.format(), request.fileSize(),
                request.fileSha256(), request.extractorVersion());
        SyncSession session = sessions.create(request.storyId(),
                request.storyId() == null ? request.newStoryTitle() : null, source);
        return ResponseBuilder.success(SessionResponse.from(session), MessagesEnum.SYNC_SESSION_CREATED);
    }

    @GetMapping("/sessions/{id}")
    public ResponseEntity<ResponseBuilder> get(@PathVariable("id") UUID id) {
        return ResponseBuilder.success(SyncResponse.from(sessions.get(id)), MessagesEnum.SYNC_FETCHED);
    }

    @PutMapping("/sessions/{id}/chunks/{chunk}")
    public ResponseEntity<ResponseBuilder> chunk(@PathVariable("id") UUID id, @PathVariable("chunk") int chunk,
                                                 @RequestBody ChunkRequest request) {
        if (request == null || request.blocks() == null) {
            throw SyncException.invalidManuscript("missing blocks");
        }
        return ResponseBuilder.success(SessionResponse.from(
                sessions.appendChunk(id, chunk, request.firstSeq(), request.blocks())), MessagesEnum.SYNC_CHUNK_SAVED);
    }

    @PutMapping(value = "/sessions/{id}/images/{sha256}", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<ResponseBuilder> image(@PathVariable("id") UUID id, @PathVariable("sha256") String sha256,
                                                 @RequestBody byte[] data) {
        return ResponseBuilder.success(SessionResponse.from(sessions.stageImage(id, sha256, data)),
                MessagesEnum.SYNC_IMAGE_SAVED);
    }

    @PostMapping("/sessions/{id}/analyze")
    public ResponseEntity<ResponseBuilder> analyze(@PathVariable("id") UUID id,
                                                   @RequestBody(required = false) AnalyzeRequest request) {
        SyncAnalysis analysis = analyze.analyze(id, request == null ? null : request.overrides());
        return ResponseBuilder.success(analysis, MessagesEnum.SYNC_ANALYZED);
    }

    @PatchMapping("/sessions/{id}/decisions")
    public ResponseEntity<ResponseBuilder> decide(@PathVariable("id") UUID id, @RequestBody DecisionsRequest request) {
        if (request == null || (request.decisions() == null && request.applyDocumentOrder() == null)) {
            throw SyncException.invalidDecision("missing decisions");
        }
        List<SyncDecision> decisions = request.decisions() == null ? List.of() : request.decisions();
        return ResponseBuilder.success(analyze.decide(id, decisions, request.applyDocumentOrder()),
                MessagesEnum.SYNC_DECISIONS_SAVED);
    }

    @GetMapping("/sessions/{id}/items/{key}/content")
    public ResponseEntity<ResponseBuilder> content(@PathVariable("id") UUID id, @PathVariable("key") String key) {
        return ResponseBuilder.success(ComparisonResponse.from(sessions.compare(id, key)),
                MessagesEnum.SYNC_CONTENT_FETCHED);
    }

    @PostMapping("/sessions/{id}/apply")
    public ResponseEntity<ResponseBuilder> apply(@PathVariable("id") UUID id) {
        return ResponseBuilder.success(apply.apply(id), MessagesEnum.SYNC_APPLIED);
    }

    @DeleteMapping("/sessions/{id}")
    public ResponseEntity<ResponseBuilder> cancel(@PathVariable("id") UUID id) {
        return ResponseBuilder.success(SessionResponse.from(sessions.cancel(id)), MessagesEnum.SYNC_CANCELLED);
    }
}
