package co.com.canalavuuna.model.sync;

/**
 * Decision del administrador sobre un elemento.
 *
 * @param include    incluirlo o excluirlo (null = sin cambio)
 * @param matchTo    para conflictos o para corregir una pareja: el id del libro o capitulo de la web, o "NEW" para
 *                   crearlo como nuevo (null = sin cambio)
 * @param updateSlug cambiar tambien la URL de un capitulo renombrado (null = no)
 */
public record SyncDecision(String itemKey, Boolean include, String matchTo, Boolean updateSlug) {

    public static final String NEW = "NEW";

    /** Esta decision sobre una anterior del mismo elemento: lo que no indica, se conserva de la anterior. */
    public SyncDecision over(SyncDecision older) {
        if (older == null) {
            return this;
        }
        Boolean keepInclude = include != null ? include : older.include();
        String keepMatch = matchTo != null ? matchTo : older.matchTo();
        Boolean keepSlug = updateSlug != null ? updateSlug : older.updateSlug();
        return new SyncDecision(itemKey, keepInclude, keepMatch, keepSlug);
    }
}
