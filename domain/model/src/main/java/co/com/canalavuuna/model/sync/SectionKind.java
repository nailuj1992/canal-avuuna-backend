package co.com.canalavuuna.model.sync;

import co.com.canalavuuna.model.story.BookKind;

/** Seccion de primer nivel del documento: es un libro del relato. */
public enum SectionKind {
    PROLOGUE,
    BOOK,
    EPILOGUE;

    public BookKind bookKind() {
        return switch (this) {
            case PROLOGUE -> BookKind.PROLOGUE;
            case BOOK -> BookKind.BOOK;
            case EPILOGUE -> BookKind.EPILOGUE;
        };
    }
}
