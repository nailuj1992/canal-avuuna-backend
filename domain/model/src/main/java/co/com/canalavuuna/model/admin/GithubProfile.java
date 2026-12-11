package co.com.canalavuuna.model.admin;

/**
 * Identidad de GitHub que devuelve el proveedor OAuth tras el login. El {@code id} numerico es lo que identifica a la
 * cuenta: el {@code login} puede cambiar (o quedar libre para otra persona), asi que solo se guarda para mostrarlo.
 */
public record GithubProfile(long id, String login, String name, String avatarUrl) {

    public GithubProfile {
        if (id <= 0) {
            throw new IllegalArgumentException("GitHub id must be positive");
        }
        if (login == null || login.isBlank() || login.length() > 100) {
            throw new IllegalArgumentException("GitHub login is required (up to 100 characters)");
        }
        name = trimToNull(name, 200);
        avatarUrl = trimToNull(avatarUrl, 500);
    }

    /** Nombre para mostrar: el nombre del perfil o, si no tiene, el login. */
    public String displayName() {
        return name != null ? name : login;
    }

    private static String trimToNull(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
    }
}
