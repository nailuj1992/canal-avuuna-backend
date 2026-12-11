package co.com.canalavuuna.model.backup.gateways;

import co.com.canalavuuna.model.backup.SiteSnapshot;

/** Convierte un respaldo en el archivo que se guarda o se descarga (JSON). */
public interface SnapshotEncoder {

    byte[] encode(SiteSnapshot snapshot);
}
