package co.com.canalavuuna.model.admin.gateways;

import co.com.canalavuuna.model.admin.IssuedAccessToken;

import java.util.UUID;

public interface AccessTokenIssuer {

    /**
     * Emite el token de sesion. Lleva tambien el id de GitHub para que cada peticion pueda comprobar que la cuenta
     * sigue en la lista de permitidos sin consultar la base de datos.
     */
    IssuedAccessToken issue(UUID adminId, long githubId);
}
