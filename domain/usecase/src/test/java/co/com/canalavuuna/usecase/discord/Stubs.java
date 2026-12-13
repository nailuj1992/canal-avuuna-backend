package co.com.canalavuuna.usecase.discord;

import co.com.canalavuuna.model.shared.PageResult;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/** Gateways de prueba sin datos: cada metodo devuelve "vacio" salvo los que se sobreescriben por nombre. */
public final class Stubs {

    private Stubs() {
    }

    public static <T> T empty(Class<T> type) {
        return stub(type, Map.of());
    }

    @SuppressWarnings("unchecked")
    public static <T> T stub(Class<T> type, Map<String, Function<Object[], Object>> answers) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (answers.containsKey(method.getName())) {
                return answers.get(method.getName()).apply(args);
            }
            Class<?> returns = method.getReturnType();
            if (returns == List.class) return List.of();
            if (returns == Map.class) return Map.of();
            if (returns == Optional.class) return Optional.empty();
            if (returns == PageResult.class) return new PageResult<>(List.of(), 0, 1, 0);
            if (returns == boolean.class) return false;
            if (returns == long.class) return 0L;
            if (returns == int.class) return 0;
            if (method.getName().equals("toString")) return "stub " + type.getSimpleName();
            return null;
        });
    }
}
