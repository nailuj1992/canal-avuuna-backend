package co.com.canalavuuna.model.sync;

/** Una sesion con su analisis (si ya se analizo) y su informe (si ya se aplico). */
public record SyncView(SyncSession session, SyncAnalysis analysis, SyncReport report) {
}
