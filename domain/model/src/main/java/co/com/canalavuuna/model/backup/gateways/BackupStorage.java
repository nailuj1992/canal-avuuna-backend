package co.com.canalavuuna.model.backup.gateways;

import co.com.canalavuuna.model.backup.BackupFile;

import java.util.List;
import java.util.Optional;

/** Almacenamiento privado de respaldos (bucket privado de Supabase Storage). */
public interface BackupStorage {

    boolean isConfigured();

    void store(String name, byte[] content);

    /** Respaldos guardados, del mas reciente al mas antiguo. */
    List<BackupFile> list();

    Optional<byte[]> read(String name);

    void delete(List<String> names);
}
