package co.com.canalavuuna.model.sync;

/** Que cambiaria en un elemento emparejado. Para un elemento nuevo, "from" va vacio. */
public record SyncChanges(String titleFrom, String titleTo, String slugFrom, String slugTo, int wordsFrom,
                          int wordsTo, boolean contentChanged, int imagesKept, int imagesAdded, int imagesRemoved) {

    public boolean titleChanged() {
        return titleTo != null && !titleTo.equals(titleFrom);
    }
}
