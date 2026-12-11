package co.com.canalavuuna.model.story;

import java.util.Comparator;

/** Orden de lectura dentro de un relato: el prologo primero, luego los libros por posicion y el epilogo al final. */
public final class BookOrder {

    public static final Comparator<Book> READING = Comparator.comparingInt((Book b) -> rank(b.getKind()))
            .thenComparingInt(Book::getPosition)
            .thenComparing(Book::getCreatedAt);

    private BookOrder() {
    }

    private static int rank(BookKind kind) {
        return switch (kind) {
            case PROLOGUE -> 0;
            case BOOK -> 1;
            case EPILOGUE -> 2;
        };
    }
}
