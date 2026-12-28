package co.com.canalavuuna.model.adaptation.gateways;

import co.com.canalavuuna.model.adaptation.AdaptationBatch;
import co.com.canalavuuna.model.adaptation.AdaptationReply;
import co.com.canalavuuna.model.adaptation.RebuiltDocument;
import co.com.canalavuuna.model.adaptation.SegmentedDocument;

import java.util.Map;

/** Documentos del editor (JSON de Tiptap) <-> fragmentos traducibles. */
public interface AdaptationDocumentCodec {

    /** Fragmentos traducibles del documento, en orden (parrafos vacios, separadores e imagenes sin texto no cuentan). */
    SegmentedDocument segment(String documentJson);

    /**
     * El mismo documento con cada fragmento sustituido por su version adaptada (por id): conserva estructura, nodos,
     * atributos e imagenes; solo cambia el texto y sus marcas.
     *
     * @throws co.com.canalavuuna.model.adaptation.exceptions.InvalidMarkupException si falta un fragmento o alguno
     *                                                                               tiene un marcado no valido
     */
    RebuiltDocument rebuild(String documentJson, Map<String, String> adaptedMarkup);

    /** Comprueba un fragmento marcado ({@code InvalidMarkupException} si no es valido). */
    void validateMarkup(String markup);

    /** Texto plano de un fragmento marcado. */
    String plainText(String markup);

    /** El contenido de una llamada a la IA, como JSON (el formato que describen las instrucciones). */
    String encodeBatch(AdaptationBatch batch);

    /**
     * Lee y valida la respuesta de la IA: JSON con {@code title} (si se pidio) y {@code units} [{id, text}]. Cada
     * fragmento debe tener un marcado valido y no quedar vacio ni resumido. Los que faltan o no cumplen van en
     * {@link AdaptationReply#problems()} (se vuelven a pedir solos); los validos se aceptan.
     *
     * @throws co.com.canalavuuna.model.adaptation.exceptions.InvalidMarkupException si la respuesta entera no cumple
     *                                                                               (no es JSON, ids desconocidos o
     *                                                                               repetidos, falta el titulo)
     */
    AdaptationReply decodeReply(String json, AdaptationBatch batch);

    /** Un objeto JSON plano de textos (peticion de titulos y descripciones). */
    String encodeFields(Map<String, String> fields);

    /**
     * Los campos de texto de un objeto JSON (respuesta de titulos y descripciones; acepta un bloque ```json).
     *
     * @throws co.com.canalavuuna.model.adaptation.exceptions.InvalidMarkupException si no es un objeto JSON
     */
    Map<String, String> decodeFields(String json);
}
