package co.com.canalavuuna.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Supabase Storage ({@code app.storage.*}). Sin {@code supabaseUrl} o {@code serviceKey} no se pueden subir imagenes.
 *
 * @param supabaseUrl URL del proyecto ("https://xxxx.supabase.co").
 * @param serviceKey  clave secreta del proyecto (service_role o sb_secret_...). Salta las politicas RLS: solo en el back,
 *                    nunca en el front, en logs ni en mensajes.
 * @param bucket      bucket publico de las imagenes; se crea solo si no existe.
 * @param backupBucket bucket PRIVADO de los respaldos; se crea solo si no existe.
 * @param timeout     tiempo maximo por peticion.
 */
@ConfigurationProperties(prefix = "app.storage")
public record SupabaseStorageProperties(String supabaseUrl, String serviceKey, String bucket, String backupBucket,
                                        Duration timeout) {

    public SupabaseStorageProperties {
        supabaseUrl = blankToNull(supabaseUrl);
        if (supabaseUrl != null && supabaseUrl.endsWith("/")) {
            supabaseUrl = supabaseUrl.substring(0, supabaseUrl.length() - 1);
        }
        serviceKey = blankToNull(serviceKey);
        bucket = bucket == null || bucket.isBlank() ? "story-images" : bucket.strip();
        backupBucket = backupBucket == null || backupBucket.isBlank() ? "backups" : backupBucket.strip();
        timeout = timeout == null ? Duration.ofSeconds(30) : timeout;
    }

    public boolean configured() {
        return supabaseUrl != null && serviceKey != null;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    /** Sin la clave: este record puede acabar en un log de configuracion. */
    @Override
    public String toString() {
        return "SupabaseStorageProperties[supabaseUrl=" + supabaseUrl + ", bucket=" + bucket + ", backupBucket=" + backupBucket
                + ", serviceKey="
                + (serviceKey == null ? "unset" : "***") + "]";
    }
}
