package co.com.canalavuuna.security.allowlist;

import co.com.canalavuuna.model.admin.gateways.AdminAllowList;

import java.util.Arrays;
import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Lista de permitidos tomada de la configuracion ({@code ADMIN_ALLOWED_GITHUB_IDS}: ids numericos de GitHub separados
 * por comas). Un valor que no sea un numero positivo hace fallar el arranque: un error de escritura no debe dejar la
 * lista vacia sin que nadie lo note.
 */
public class ConfiguredAdminAllowList implements AdminAllowList {

    private final Set<Long> githubIds;

    public ConfiguredAdminAllowList(Collection<Long> githubIds) {
        this.githubIds = Set.copyOf(githubIds);
    }

    public static ConfiguredAdminAllowList parse(String commaSeparatedIds) {
        if (commaSeparatedIds == null || commaSeparatedIds.isBlank()) {
            return new ConfiguredAdminAllowList(Set.of());
        }
        Set<Long> ids = Arrays.stream(commaSeparatedIds.split(","))
                .map(String::strip)
                .filter(value -> !value.isEmpty())
                .map(ConfiguredAdminAllowList::parseId)
                .collect(Collectors.toSet());
        return new ConfiguredAdminAllowList(ids);
    }

    private static Long parseId(String value) {
        try {
            long id = Long.parseLong(value);
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    "ADMIN_ALLOWED_GITHUB_IDS must contain numeric GitHub ids, got: '" + value + "'");
        }
    }

    @Override
    public boolean allows(long githubId) {
        return githubIds.contains(githubId);
    }

    public boolean isEmpty() {
        return githubIds.isEmpty();
    }
}
