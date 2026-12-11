package co.com.canalavuuna.model.youtube.gateways;

/** Ejecuta una tarea fuera del hilo de la peticion (la sincronizacion manual puede tardar un minuto). */
public interface BackgroundRunner {

    void run(Runnable task);
}
