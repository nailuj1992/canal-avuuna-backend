package co.com.canalavuuna.model.sync;

/** Trozo de texto con el mismo formato dentro de un bloque. */
public record ManuscriptRun(String text, boolean bold, boolean italic, boolean underline, boolean strike) {

    public ManuscriptRun {
        text = text == null ? "" : text;
    }

    public static ManuscriptRun plain(String text) {
        return new ManuscriptRun(text, false, false, false, false);
    }
}
