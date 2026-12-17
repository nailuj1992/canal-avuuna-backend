package co.com.canalavuuna.persistence.sync;

import co.com.canalavuuna.model.sync.ChapterDraftContent;
import co.com.canalavuuna.model.sync.ManuscriptBlock;
import co.com.canalavuuna.model.sync.SourceKind;
import co.com.canalavuuna.model.sync.StagedImage;
import co.com.canalavuuna.model.sync.StructureOverride;
import co.com.canalavuuna.model.sync.SyncAnalysis;
import co.com.canalavuuna.model.sync.SyncDecision;
import co.com.canalavuuna.model.sync.SyncReport;
import co.com.canalavuuna.model.sync.SyncSession;
import co.com.canalavuuna.model.sync.SyncSource;
import co.com.canalavuuna.model.sync.SyncStatus;
import co.com.canalavuuna.model.sync.SyncView;
import co.com.canalavuuna.model.sync.gateways.SyncSessionRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Sesiones de sincronizacion (esquema {@code sync}). Lo extraido del documento, el analisis y las decisiones se
 * guardan como JSON: son datos temporales que solo lee la sincronizacion.
 */
@Repository
public class SyncSessionRepositoryAdapter implements SyncSessionRepository {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TypeReference<List<ManuscriptBlock>> BLOCKS = new TypeReference<>() { };
    private static final TypeReference<List<StructureOverride>> OVERRIDES = new TypeReference<>() { };
    private static final TypeReference<List<SyncDecision>> DECISIONS = new TypeReference<>() { };
    private static final TypeReference<List<String>> STRINGS = new TypeReference<>() { };
    private static final String OPEN = "('UPLOADING', 'ANALYZED')";
    private static final String COLUMNS = "id, story_id, new_story_title, source_name, source_kind, source_size, "
            + "source_sha256, extractor_version, status, block_count, text_length, next_chunk, image_count, "
            + "image_bytes, base_revision, apply_order, created_at, updated_at, expires_at";
    private static final String SELECT_SESSION = "SELECT " + COLUMNS + " FROM sync.session ";

    private final JdbcClient jdbc;

    public SyncSessionRepositoryAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void save(SyncSession s) {
        jdbc.sql("INSERT INTO sync.session (" + COLUMNS + ") VALUES (:id, :story, :title, :name, :kind, :size, :sha, "
                        + ":extractor, :status, :blocks, :text, :chunk, :images, :imageBytes, :revision, :order, :created, "
                        + ":updated, :expires) ON CONFLICT (id) DO UPDATE SET status = :status, block_count = :blocks, "
                        + "text_length = :text, next_chunk = :chunk, image_count = :images, image_bytes = :imageBytes, "
                        + "base_revision = :revision, apply_order = :order, updated_at = :updated, "
                        + "expires_at = :expires")
                .param("id", s.getId()).param("story", s.getStoryId()).param("title", s.getNewStoryTitle())
                .param("name", s.getSource().name()).param("kind", s.getSource().kind().name())
                .param("size", s.getSource().size()).param("sha", s.getSource().sha256())
                .param("extractor", s.getSource().extractorVersion()).param("status", s.getStatus().name())
                .param("blocks", s.getBlockCount()).param("text", s.getTextLength()).param("chunk", s.getNextChunk())
                .param("images", s.getImageCount()).param("imageBytes", s.getImageBytes())
                .param("revision", s.getBaseRevision()).param("order", s.isApplyOrder())
                .param("created", ts(s.getCreatedAt()))
                .param("updated", ts(s.getUpdatedAt())).param("expires", ts(s.getExpiresAt()))
                .update();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SyncSession> findById(UUID id) {
        return jdbc.sql(SELECT_SESSION + "WHERE id = ?").param(id)
                .query(SyncSessionRepositoryAdapter::session).optional();
    }

    @Override
    @Transactional(readOnly = true)
    public int countOpen(Instant now) {
        return jdbc.sql("SELECT count(*) FROM sync.session WHERE status IN " + OPEN + " AND expires_at > ?")
                .param(ts(now)).query(Integer.class).single();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SyncSession> findRecent(int limit) {
        return jdbc.sql(SELECT_SESSION + "ORDER BY updated_at DESC LIMIT ?").param(limit)
                .query(SyncSessionRepositoryAdapter::session).list();
    }

    @Override
    @Transactional
    public void saveChunk(UUID sessionId, int chunk, List<ManuscriptBlock> blocks) {
        jdbc.sql("INSERT INTO sync.block_chunk (session_id, seq, block_count, payload) VALUES (?, ?, ?, ?) "
                        + "ON CONFLICT DO NOTHING")
                .params(sessionId, chunk, blocks.size(), JSON.writeValueAsString(blocks)).update();
    }

    @Override
    public void forEachBlock(UUID sessionId, Consumer<ManuscriptBlock> consumer) {
        List<Integer> chunks = jdbc.sql("SELECT seq FROM sync.block_chunk WHERE session_id = ? ORDER BY seq")
                .param(sessionId).query(Integer.class).list();
        for (Integer chunk : chunks) {
            String payload = jdbc.sql("SELECT payload FROM sync.block_chunk WHERE session_id = ? AND seq = ?")
                    .params(sessionId, chunk).query(String.class).single();
            JSON.readValue(payload, BLOCKS).forEach(consumer);
        }
    }

    @Override
    @Transactional
    public boolean saveImage(UUID sessionId, StagedImage image) {
        return jdbc.sql("INSERT INTO sync.image (session_id, sha256, content_type, size_bytes, data) "
                        + "VALUES (?, ?, ?, ?, ?) ON CONFLICT DO NOTHING")
                .params(sessionId, image.sha256(), image.contentType(), image.data().length, image.data())
                .update() == 1;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, String> imageTypes(UUID sessionId) {
        Map<String, String> result = new LinkedHashMap<>();
        jdbc.sql("SELECT sha256, content_type FROM sync.image WHERE session_id = ? ORDER BY sha256").param(sessionId)
                .query(rs -> {
                    result.put(rs.getString(1), rs.getString(2));
                });
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<StagedImage> findImage(UUID sessionId, String sha256) {
        return jdbc.sql("SELECT sha256, content_type, data FROM sync.image WHERE session_id = ? AND sha256 = ?")
                .params(sessionId, sha256)
                .query((rs, n) -> new StagedImage(rs.getString(1), rs.getString(2), rs.getBytes(3))).optional();
    }

    @Override
    @Transactional
    public void deleteDrafts(UUID sessionId) {
        jdbc.sql("DELETE FROM sync.chapter_draft WHERE session_id = ?").param(sessionId).update();
    }

    @Override
    @Transactional
    public void saveDrafts(UUID sessionId, Collection<ChapterDraftContent> drafts) {
        for (ChapterDraftContent d : drafts) {
            jdbc.sql("INSERT INTO sync.chapter_draft (session_id, draft_key, title, word_count, content, plain_text, "
                            + "content_hash, images) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")
                    .params(sessionId, d.key(), d.title(), d.wordCount(), d.content(), d.plainText(), d.contentHash(),
                            JSON.writeValueAsString(d.images()))
                    .update();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ChapterDraftContent> findDraft(UUID sessionId, String key) {
        return jdbc.sql("SELECT draft_key, title, word_count, content, plain_text, content_hash, images "
                        + "FROM sync.chapter_draft WHERE session_id = ? AND draft_key = ?")
                .params(sessionId, key).query((rs, n) -> draft(rs, true)).optional();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChapterDraftContent> findDrafts(UUID sessionId, Collection<String> keys) {
        if (keys.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT draft_key, title, word_count, content, plain_text, content_hash, images "
                        + "FROM sync.chapter_draft WHERE session_id = :id AND draft_key IN (:keys)")
                .param("id", sessionId).param("keys", keys).query((rs, n) -> draft(rs, true)).list();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChapterDraftContent> findDraftFacts(UUID sessionId) {
        return jdbc.sql("SELECT draft_key, title, word_count, NULL AS content, plain_text, content_hash, images "
                        + "FROM sync.chapter_draft WHERE session_id = ?")
                .param(sessionId).query((rs, n) -> draft(rs, false)).list();
    }

    @Override
    @Transactional
    public void saveAnalysis(UUID sessionId, SyncAnalysis analysis) {
        saveColumn(sessionId, "analysis", analysis);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SyncAnalysis> findAnalysis(UUID sessionId) {
        return column(sessionId, "analysis").map(json -> JSON.readValue(json, SyncAnalysis.class));
    }

    @Override
    @Transactional
    public void saveOverrides(UUID sessionId, List<StructureOverride> overrides) {
        saveColumn(sessionId, "overrides", overrides);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StructureOverride> findOverrides(UUID sessionId) {
        return column(sessionId, "overrides").map(json -> JSON.readValue(json, OVERRIDES)).orElse(List.of());
    }

    @Override
    @Transactional
    public void saveDecisions(UUID sessionId, List<SyncDecision> decisions) {
        saveColumn(sessionId, "decisions", decisions);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SyncDecision> findDecisions(UUID sessionId) {
        return column(sessionId, "decisions").map(json -> JSON.readValue(json, DECISIONS)).orElse(List.of());
    }

    @Override
    @Transactional
    public void saveReport(UUID sessionId, SyncReport report) {
        jdbc.sql("UPDATE sync.session SET report = ?, story_id = COALESCE(story_id, ?) WHERE id = ?")
                .params(JSON.writeValueAsString(report), report.storyId(), sessionId).update();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SyncView> findHistory(UUID storyId, int limit) {
        String select = "SELECT " + COLUMNS + ", report FROM sync.session WHERE status = 'APPLIED' "
                + "AND report IS NOT NULL ";
        String order = "ORDER BY updated_at DESC LIMIT :limit";
        var query = storyId == null ? jdbc.sql(select + order)
                : jdbc.sql(select + "AND story_id = :story " + order).param("story", storyId);
        return query.param("limit", limit).query((rs, n) -> new SyncView(session(rs, n), null,
                JSON.readValue(rs.getString("report"), SyncReport.class).summary())).list();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SyncReport> findReport(UUID sessionId) {
        return column(sessionId, "report").map(json -> JSON.readValue(json, SyncReport.class));
    }

    @Override
    @Transactional
    public void purgeData(UUID sessionId) {
        jdbc.sql("DELETE FROM sync.block_chunk WHERE session_id = ?").param(sessionId).update();
        jdbc.sql("DELETE FROM sync.image WHERE session_id = ?").param(sessionId).update();
        jdbc.sql("DELETE FROM sync.chapter_draft WHERE session_id = ?").param(sessionId).update();
        jdbc.sql("UPDATE sync.session SET analysis = NULL, overrides = NULL, decisions = NULL WHERE id = ?")
                .param(sessionId).update();
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> findPurgeable(Instant now) {
        return jdbc.sql("SELECT s.id FROM sync.session s WHERE (s.status IN " + OPEN + " AND s.expires_at <= :now) "
                        + "OR (s.status NOT IN " + OPEN + " AND (s.analysis IS NOT NULL "
                        + "OR EXISTS (SELECT 1 FROM sync.block_chunk c WHERE c.session_id = s.id) "
                        + "OR EXISTS (SELECT 1 FROM sync.image i WHERE i.session_id = s.id) "
                        + "OR EXISTS (SELECT 1 FROM sync.chapter_draft d WHERE d.session_id = s.id)))")
                .param("now", ts(now)).query(UUID.class).list();
    }

    // ------------------------------------------------------------------------------------------------- ayudas

    private void saveColumn(UUID sessionId, String column, Object value) {
        jdbc.sql("UPDATE sync.session SET " + column + " = ? WHERE id = ?")
                .params(JSON.writeValueAsString(value), sessionId).update();
    }

    private Optional<String> column(UUID sessionId, String column) {
        return jdbc.sql(String.format("SELECT %s FROM sync.session WHERE id = ?", column)).param(sessionId)
                .query((rs, n) -> Optional.ofNullable(rs.getString(1))).optional().flatMap(o -> o);
    }

    private static ChapterDraftContent draft(ResultSet rs, boolean withContent) throws SQLException {
        return new ChapterDraftContent(rs.getString("draft_key"), rs.getString("title"), rs.getInt("word_count"),
                withContent ? rs.getString("content") : null, rs.getString("plain_text"),
                rs.getString("content_hash"), JSON.readValue(rs.getString("images"), STRINGS));
    }

    private static SyncSession session(ResultSet rs, int row) throws SQLException {
        long revision = rs.getLong("base_revision");
        Long baseRevision = rs.wasNull() ? null : revision;
        return SyncSession.builder()
                .id(rs.getObject("id", UUID.class))
                .storyId(rs.getObject("story_id", UUID.class))
                .newStoryTitle(rs.getString("new_story_title"))
                .source(new SyncSource(rs.getString("source_name"), SourceKind.valueOf(rs.getString("source_kind")),
                        rs.getLong("source_size"), rs.getString("source_sha256"),
                        rs.getString("extractor_version")))
                .status(SyncStatus.valueOf(rs.getString("status")))
                .blockCount(rs.getInt("block_count"))
                .textLength(rs.getLong("text_length"))
                .nextChunk(rs.getInt("next_chunk"))
                .imageCount(rs.getInt("image_count"))
                .imageBytes(rs.getLong("image_bytes"))
                .baseRevision(baseRevision)
                .applyOrder(rs.getBoolean("apply_order"))
                .createdAt(rs.getTimestamp("created_at").toInstant())
                .updatedAt(rs.getTimestamp("updated_at").toInstant())
                .expiresAt(rs.getTimestamp("expires_at").toInstant())
                .build();
    }

    private static Timestamp ts(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }
}
