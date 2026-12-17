package co.com.canalavuuna.model.sync.gateways;

import co.com.canalavuuna.model.sync.SyncPlan;

import java.util.UUID;

/** Escribe una sincronizacion en los relatos. */
public interface SyncPlanWriter {

    /**
     * Revision actual de la estructura del relato (sube con cada cambio de sus libros y capitulos, venga de donde
     * venga).
     */
    long currentRevision(UUID storyId);

    /**
     * Aplica el plan completo en una transaccion, con la fila del relato bloqueada: si la revision ya no es la esperada, o
     * si algun capitulo cambio de version o algun libro de fecha, no aplica nada.
     *
     * @throws co.com.canalavuuna.model.sync.exceptions.SyncException (stale) en ese caso
     */
    void apply(SyncPlan plan);
}
