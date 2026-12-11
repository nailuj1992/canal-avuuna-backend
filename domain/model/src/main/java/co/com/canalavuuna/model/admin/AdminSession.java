package co.com.canalavuuna.model.admin;

/** Resultado de un inicio de sesion correcto: el administrador y su token de sesion. */
public record AdminSession(AdminUser admin, IssuedAccessToken accessToken) {
}
