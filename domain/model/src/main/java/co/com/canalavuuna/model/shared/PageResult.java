package co.com.canalavuuna.model.shared;

import java.util.List;
import java.util.function.Function;

/** Una pagina de resultados: los elementos, la pagina pedida (desde 0), su tamaño y el total de elementos. */
public record PageResult<T>(List<T> items, int page, int size, long total) {

    public PageResult {
        items = List.copyOf(items);
    }

    public <R> PageResult<R> map(Function<T, R> mapper) {
        return new PageResult<>(items.stream().map(mapper).toList(), page, size, total);
    }
}
