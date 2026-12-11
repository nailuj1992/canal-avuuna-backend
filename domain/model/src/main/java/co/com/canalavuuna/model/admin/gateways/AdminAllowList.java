package co.com.canalavuuna.model.admin.gateways;

/** Cuentas de GitHub (por id numerico) que pueden administrar el sitio. */
public interface AdminAllowList {

    boolean allows(long githubId);
}
