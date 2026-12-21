package co.com.canalavuuna.model.messages;

/**
 * Catalogo central de mensajes de la API: estado HTTP, texto en ingles (idioma por defecto) y codigo de operacion. La
 * traduccion al español vive en {@code messages_es.properties} del modulo api-rest, con el codigo de operacion como
 * clave. Toda entrada nueva necesita su linea en español.
 */
public enum MessagesEnum {

    BAD_REQUEST(400, "Invalid input data", "40"),
    UNAUTHORIZED(401, "Not authenticated", "41"),
    FORBIDDEN(403, "Not allowed", "43"),
    NOT_FOUND(404, "Resource not found", "44"),
    PERSISTENCE_ERROR(409, "Persistence error", "48"),
    INTEGRATION_ERROR(500, "External integration error", "51"),
    UNKNOWN_ERROR(500, "Unknown error, we will fix it very soon", "52"),
    SERVICE_UNAVAILABLE(503, "Service busy, try again in a few seconds", "53"),

    // --- Admin session ---
    ADMIN_FETCHED(200, "Administrator retrieved", "ADM-0001"),
    LOGOUT_OK(200, "Session closed", "ADM-0002"),
    ADMIN_NOT_ALLOWED(403, "This GitHub account is not allowed to administer the site", "ADM-0403"),
    ADMIN_NOT_FOUND(404, "Administrator not found", "ADM-0404"),
    ORIGIN_NOT_ALLOWED(403, "Origin not allowed", "ADM-0405"),

    // --- Links ---
    LINKS_FETCHED(200, "Links retrieved", "LNK-0001"),
    LINK_CREATED(201, "Link created", "LNK-0002"),
    LINK_UPDATED(200, "Link updated", "LNK-0003"),
    LINK_DELETED(200, "Link deleted", "LNK-0004"),
    LINKS_REORDERED(200, "Links reordered", "LNK-0005"),
    LINK_INVALID(400, "Invalid link: it needs a platform, a label of up to 60 characters and an https URL", "LNK-0400"),
    LINK_NOT_FOUND(404, "Link not found", "LNK-0404"),
    LINK_ORDER_MISMATCH(409, "The new order must list every link exactly once; reload and try again", "LNK-0409"),

    // --- YouTube catalog ---
    VIDEOS_FETCHED(200, "Videos retrieved", "YT-0001"),
    PLAYLISTS_FETCHED(200, "Playlists retrieved", "YT-0002"),
    YOUTUBE_STATUS_FETCHED(200, "YouTube sync status retrieved", "YT-0003"),
    YOUTUBE_SYNC_STARTED(202, "Sync started", "YT-0004"),
    PLAYLIST_NOT_FOUND(404, "Playlist not found", "YT-0404"),
    YOUTUBE_SYNC_RUNNING(409, "A sync is already running", "YT-0409"),
    YOUTUBE_SYNC_TOO_SOON(429, "Wait a minute before syncing again", "YT-0429"),
    YOUTUBE_NOT_CONFIGURED(503, "YouTube sync is not configured: set YOUTUBE_API_KEY and YOUTUBE_CHANNEL_ID", "YT-0503"),

    // --- Stories ---
    STORIES_FETCHED(200, "Stories retrieved", "STY-0001"),
    BOOK_CREATED(201, "Book created", "STY-0002"),
    BOOK_UPDATED(200, "Book updated", "STY-0003"),
    BOOK_DELETED(200, "Book deleted", "STY-0004"),
    BOOKS_REORDERED(200, "Books reordered", "STY-0005"),
    CHAPTER_CREATED(201, "Chapter created", "STY-0006"),
    CHAPTER_UPDATED(200, "Chapter saved", "STY-0007"),
    CHAPTER_DELETED(200, "Chapter deleted", "STY-0008"),
    CHAPTERS_REORDERED(200, "Chapters reordered", "STY-0009"),
    CHAPTER_PUBLICATION_UPDATED(200, "Publication updated", "STY-0010"),
    CHAPTER_FETCHED(200, "Chapter retrieved", "STY-0011"),
    STORY_CREATED(201, "Story created", "STY-0012"),
    STORY_UPDATED(200, "Story updated", "STY-0013"),
    STORY_DELETED(200, "Story deleted", "STY-0014"),
    STORIES_REORDERED(200, "Stories reordered", "STY-0015"),
    STORY_INVALID(400, "Invalid data: check the title (up to 150 characters) and the URL slug (lowercase letters, digits and hyphens)", "STY-0400"),
    CHAPTER_EMPTY(400, "An empty chapter cannot be published", "STY-0401"),
    SCHEDULE_IN_PAST(400, "The scheduled date must be in the future", "STY-0402"),
    BOOK_NOT_FOUND(404, "Book not found", "STY-0404"),
    STORY_NOT_FOUND(404, "Story not found", "STY-0424"),
    CHAPTER_NOT_FOUND(404, "Chapter not found", "STY-0414"),
    STORY_SLUG_IN_USE(409, "That URL slug is already in use", "STY-0409"),
    CHAPTER_VERSION_CONFLICT(409, "The chapter was saved somewhere else after you opened it; reload it before saving", "STY-0419"),
    BOOK_NOT_EMPTY(409, "Delete the book's chapters before deleting it", "STY-0429"),
    STORY_NOT_EMPTY(409, "Delete the story's books before deleting it", "STY-0449"),
    DUPLICATE_BOOK_KIND(409, "A story can have only one prologue and one epilogue", "STY-0459"),
    STORY_ORDER_MISMATCH(409, "The new order must list every item exactly once; reload and try again", "STY-0439"),

    // --- Images ---
    IMAGE_UPLOADED(201, "Image uploaded", "IMG-0001"),
    IMAGE_INVALID(400, "The file must be a JPEG, PNG, WebP or GIF image", "IMG-0400"),
    IMAGE_TOO_LARGE(413, "The image must be at most 5 MB", "IMG-0413"),
    IMAGE_UPLOAD_FAILED(502, "The image could not be stored; try again", "IMG-0502"),
    IMAGE_STORAGE_NOT_CONFIGURED(503, "Image storage is not configured: set SUPABASE_URL and SUPABASE_SERVICE_KEY", "IMG-0503"),

    // Sincronizacion de documentos (DOCX) con los relatos
    SYNC_SESSION_CREATED(201, "Sync started", "SYN-0001"),
    SYNC_CHUNK_SAVED(200, "Document part received", "SYN-0002"),
    SYNC_IMAGE_SAVED(200, "Image received", "SYN-0003"),
    SYNC_ANALYZED(200, "Document analyzed", "SYN-0004"),
    SYNC_DECISIONS_SAVED(200, "Choices saved", "SYN-0005"),
    SYNC_APPLIED(200, "Sync applied", "SYN-0006"),
    SYNC_CANCELLED(200, "Sync cancelled", "SYN-0007"),
    SYNC_FETCHED(200, "Sync retrieved", "SYN-0008"),
    SYNC_CONTENT_FETCHED(200, "Chapter content retrieved", "SYN-0009"),
    SYNC_INVALID_MANUSCRIPT(400, "The extracted document is not valid", "SYN-0400"),
    SYNC_INVALID_IMAGE(400, "The image is not valid: it must be a JPEG, PNG, WebP or GIF of at most 5 MB whose fingerprint matches", "SYN-0401"),
    SYNC_INVALID_DECISION(400, "That choice is not valid for this item", "SYN-0402"),
    SYNC_NOT_FOUND(404, "Sync not found", "SYN-0404"),
    SYNC_WRONG_STEP(409, "The sync is not at that step; reload it", "SYN-0409"),
    SYNC_STALE(409, "The story changed after the analysis (another edit, new chapter or reorder); analyze the document again", "SYN-0419"),
    SYNC_LIMIT_EXCEEDED(413, "The document exceeds the sync limits", "SYN-0413"),
    SYNC_UNRESOLVED(422, "Resolve or exclude the conflicts and errors before applying", "SYN-0422"),
    SYNC_TOO_MANY_SESSIONS(429, "There are too many syncs in progress; finish or cancel one", "SYN-0429"),

    // Respaldos y exportacion
    BACKUPS_FETCHED(200, "Backups retrieved", "BKP-0001"),
    BACKUP_CREATED(201, "Backup created", "BKP-0002"),
    BACKUP_NOT_FOUND(404, "Backup not found", "BKP-0404"),
    BACKUP_FAILED(502, "The backup could not be stored; try again", "BKP-0502"),
    BACKUP_STORAGE_NOT_CONFIGURED(503, "Backup storage is not configured: set SUPABASE_URL and SUPABASE_SERVICE_KEY", "BKP-0503"),

    // Discord: canal donde se anuncian los capitulos
    DISCORD_STATUS_FETCHED(200, "Discord status retrieved", "DSC-0001"),
    DISCORD_DISCONNECTED(200, "Discord channel disconnected", "DSC-0003"),
    DISCORD_TEST_SENT(200, "Test message sent", "DSC-0004"),
    DISCORD_TEMPLATES_FETCHED(200, "Discord messages retrieved", "DSC-0005"),
    DISCORD_TEMPLATE_SAVED(200, "Discord message saved", "DSC-0006"),
    DISCORD_TEMPLATE_RESET(200, "Discord message restored to its default text", "DSC-0007"),
    DISCORD_INVALID_ROLE(400, "The role must be the numeric id of a Discord role", "DSC-0400"),
    DISCORD_INVALID_TEMPLATE(400, "The message must include {enlace} (except live streams), use only its own variables and have at most 1800 characters", "DSC-0401"),
    DISCORD_NOT_CONNECTED(409, "No Discord channel is connected", "DSC-0409"),
    DISCORD_REQUEST_FAILED(502, "Discord did not accept the request; try again", "DSC-0502"),
    DISCORD_NOT_CONFIGURED(503, "Discord is not configured: set DISCORD_CLIENT_ID and DISCORD_CLIENT_SECRET", "DSC-0503"),

    // Twitch: avisos de directo
    TWITCH_STATUS_FETCHED(200, "Twitch status retrieved", "TWT-0001"),
    TWITCH_CONNECTED(200, "Twitch channel connected", "TWT-0002"),
    TWITCH_DISCONNECTED(200, "Twitch channel disconnected", "TWT-0003"),
    TWITCH_SETTINGS_SAVED(200, "Twitch live settings saved", "TWT-0004"),
    TWITCH_INVALID_SETTINGS(400, "The wait before announcing a live must be between 0 and 600 seconds", "TWT-0401"),
    TWITCH_INVALID_LOGIN(400, "Write the Twitch channel name as it appears in its URL (twitch.tv/name)", "TWT-0400"),
    TWITCH_USER_NOT_FOUND(404, "There is no Twitch channel with that name", "TWT-0404"),
    TWITCH_REQUEST_FAILED(502, "Twitch did not accept the request; try again", "TWT-0502"),
    TWITCH_NOT_CONFIGURED(503, "Twitch is not configured: set TWITCH_CLIENT_ID and TWITCH_CLIENT_SECRET", "TWT-0503"),

    // Twitch: clips
    CLIPS_FETCHED(200, "Clips retrieved", "CLP-0001"),
    CLIPS_STATUS_FETCHED(200, "Clips status retrieved", "CLP-0002"),
    CLIPS_SYNCED(200, "Clips synced", "CLP-0003"),
    CLIP_VISIBILITY_UPDATED(200, "Clip visibility updated", "CLP-0004"),
    CLIPS_CHANNEL_CONNECTED(200, "Twitch channel for clips connected", "CLP-0005"),
    CLIPS_CHANNEL_DISCONNECTED(200, "Twitch channel for clips disconnected", "CLP-0006"),
    CLIP_NOT_FOUND(404, "Clip not found", "CLP-0404"),
    TWITCH_CHANNEL_MISSING(409, "Connect a Twitch channel first", "CLP-0409"),
    CLIP_SYNC_RUNNING(409, "A clips sync is already running", "CLP-0410"),
    CLIP_SYNC_TOO_SOON(429, "Wait a minute before syncing again", "CLP-0429"),

    // Adaptaciones (traduccion asistida por IA; el español es siempre el original)
    ADAPTATIONS_FETCHED(200, "Adaptations retrieved", "ADP-0001"),
    ADAPTATION_FETCHED(200, "Adaptation retrieved", "ADP-0002"),
    ADAPTATION_REQUESTED(202, "Adaptation requested: it is being generated", "ADP-0003"),
    ADAPTATION_REVISION_SAVED(200, "Adaptation saved", "ADP-0004"),
    ADAPTATION_APPROVED(200, "Adaptation approved", "ADP-0005"),
    ADAPTATION_DISCARDED(200, "Proposal discarded", "ADP-0006"),
    ADAPTATION_PUBLISHED(200, "Adaptation published", "ADP-0007"),
    ADAPTATION_UNPUBLISHED(200, "Adaptation unpublished", "ADP-0008"),
    ADAPTATION_GENERATION_FETCHED(200, "Generation retrieved", "ADP-0009"),
    ADAPTATION_REVISION_CREATED(201, "Draft created", "ADP-0010"),
    GLOSSARY_FETCHED(200, "Glossary retrieved", "ADP-0011"),
    GLOSSARY_TERM_SAVED(200, "Glossary term saved", "ADP-0012"),
    GLOSSARY_TERM_DELETED(200, "Glossary term deleted", "ADP-0013"),
    STYLE_GUIDE_FETCHED(200, "Style guide retrieved", "ADP-0014"),
    STYLE_GUIDE_SAVED(200, "Style guide saved", "ADP-0015"),
    TITLE_ADAPTATIONS_FETCHED(200, "Title translations retrieved", "ADP-0016"),
    TITLE_ADAPTATION_GENERATED(200, "Title translation proposed by the AI: review it before publishing", "ADP-0017"),
    TITLE_ADAPTATION_SAVED(200, "Title translation proposal saved", "ADP-0018"),
    TITLE_ADAPTATION_PUBLISHED(200, "Title translation published", "ADP-0019"),
    TITLE_ADAPTATION_DISCARDED(200, "Title translation proposal discarded", "ADP-0020"),
    TITLE_ADAPTATION_UNPUBLISHED(200, "Title translation unpublished", "ADP-0021"),
    AI_HISTORY_FETCHED(200, "AI generation history retrieved", "ADP-0022"),
    ADAPTATION_INVALID(400, "Invalid adaptation data", "ADP-0400"),
    ADAPTATION_LOCALE_UNSUPPORTED(400, "That language is not supported for adaptations", "ADP-0401"),
    ADAPTATION_SOURCE_EMPTY(400, "The original chapter has no text to adapt", "ADP-0402"),
    GLOSSARY_TERM_INVALID(400, "Invalid glossary term: source and target terms of up to 120 characters and a treatment", "ADP-0403"),
    ADAPTATION_NOT_FOUND(404, "Adaptation not found", "ADP-0404"),
    ADAPTATION_NOT_AVAILABLE(404, "This chapter is not available in that language", "ADP-0405"),
    GLOSSARY_TERM_NOT_FOUND(404, "Glossary term not found", "ADP-0406"),
    ADAPTATION_CONFLICT(409, "The adaptation changed after you opened it; reload it and try again", "ADP-0409"),
    ADAPTATION_WRONG_STATE(409, "That action is not possible in the current state of the adaptation", "ADP-0410"),
    ADAPTATION_STALE_PROPOSAL(409, "This proposal is based on an older original than the current adaptation; it cannot replace it", "ADP-0411"),
    GLOSSARY_TERM_DUPLICATE(409, "That term is already in the glossary", "ADP-0412"),
    ADAPTATION_SOURCE_TOO_LARGE(413, "The chapter is too long to adapt automatically", "ADP-0413"),
    ADAPTATION_LIMIT_REACHED(429, "The daily limit of AI generations has been reached; try again later", "ADP-0429"),
    ADAPTATION_PROVIDER_FAILED(502, "The AI provider did not answer correctly", "ADP-0502"),
    ADAPTATION_NOT_CONFIGURED(503, "AI adaptations are not configured: set OPENAI_API_KEY", "ADP-0503");

    private final int code;
    private final String message;
    private final String operationCode;

    MessagesEnum(int code, String message, String operationCode) {
        this.code = code;
        this.message = message;
        this.operationCode = operationCode;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public String getOperationCode() {
        return operationCode;
    }

    public static MessagesEnum findByOpCode(String operationCode) {
        for (MessagesEnum value : values()) {
            if (value.operationCode.equals(operationCode)) {
                return value;
            }
        }
        return null;
    }
}
