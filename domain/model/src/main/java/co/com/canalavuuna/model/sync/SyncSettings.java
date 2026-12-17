package co.com.canalavuuna.model.sync;

/** Ajustes de la sincronizacion. */
public record SyncSettings(ManuscriptLimits limits, DetectionSettings detection, MatchingThresholds matching) {

    public static final SyncSettings DEFAULTS = new SyncSettings(ManuscriptLimits.DEFAULTS, DetectionSettings.DEFAULTS,
            MatchingThresholds.DEFAULTS);
}
