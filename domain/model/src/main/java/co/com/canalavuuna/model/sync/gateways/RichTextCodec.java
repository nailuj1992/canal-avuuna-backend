package co.com.canalavuuna.model.sync.gateways;

import co.com.canalavuuna.model.sync.ContentFacts;
import co.com.canalavuuna.model.sync.ManuscriptBlock;
import co.com.canalavuuna.model.sync.RenderedContent;

import java.util.List;
import java.util.function.UnaryOperator;

/** Conversion entre el manuscrito y el formato del editor (JSON de Tiptap). */
public interface RichTextCodec {

    /**
     * Convierte el texto de un capitulo. El resultado ya paso la misma validacion que el editor.
     *
     * @param imageUrl       URL publica de cada imagen por su huella (null si no se puede usar: se omite con aviso)
     * @param imageUrlPrefix de donde pueden venir las imagenes (null = no se admiten)
     */
    RenderedContent render(List<ManuscriptBlock> blocks, UnaryOperator<String> imageUrl, String imageUrlPrefix);

    /** Datos de un texto ya guardado. */
    ContentFacts inspect(String documentJson);
}
