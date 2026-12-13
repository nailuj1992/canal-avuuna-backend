package co.com.canalavuuna.model.site.gateways;

/** Enlaces publicos del sitio. */
public interface SiteLinks {

    /**
     * Enlace para compartir un capitulo ({@code /share/...}): Discord, X o WhatsApp lo despliegan con titulo, extracto
     * e imagen, y quien lo abre llega al capitulo.
     */
    String chapterShareUrl(String storySlug, String bookSlug, String chapterSlug);
}
