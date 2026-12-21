package co.com.canalavuuna.model.adaptation.gateways;

/** Ejecuta las generaciones fuera de la peticion HTTP (pueden tardar minutos). */
public interface AdaptationWorker {

    void submit(Runnable task);
}
