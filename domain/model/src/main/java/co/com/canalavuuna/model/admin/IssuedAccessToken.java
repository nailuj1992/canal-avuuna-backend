package co.com.canalavuuna.model.admin;

import java.time.Instant;

/** Token de sesion firmado y su vencimiento. */
public record IssuedAccessToken(String token, Instant expiresAt) {
}
