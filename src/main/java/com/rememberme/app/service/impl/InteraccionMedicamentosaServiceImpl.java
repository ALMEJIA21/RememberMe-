package com.rememberme.app.service.impl;

import com.rememberme.app.dto.ResultadoInteraccionDto;
import com.rememberme.app.service.InteraccionMedicamentosaService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Implementación basada en la API pública openFDA (api.fda.gov), que expone en formato
 * JSON las fichas técnicas (labels) de medicamentos aprobados por la FDA de EE. UU.
 * <p>
 * Esta NO es una comparación estructurada "fármaco A + fármaco B = riesgo X": openFDA no
 * ofrece eso de forma gratuita (la API de interacciones de la NLM que sí lo hacía fue
 * discontinuada en 2024). Lo que se consulta aquí es el texto de advertencias de
 * interacción que cada fabricante publica en la ficha técnica de un único principio
 * activo, usando el nombre genérico en inglés registrado ante la FDA. Por eso la
 * coincidencia con el nombre en español que el cuidador escribió en {@code principioActivo}
 * es aproximada (se compara solo la primera palabra, sin acentos).
 */
@Service
@RequiredArgsConstructor
public class InteraccionMedicamentosaServiceImpl implements InteraccionMedicamentosaService {

    private static final Logger log = LoggerFactory.getLogger(InteraccionMedicamentosaServiceImpl.class);

    private static final String BASE_URL = "https://api.fda.gov/drug/label.json";

    private final RestTemplateBuilder restTemplateBuilder;

    @Override
    public ResultadoInteraccionDto consultarAdvertencias(String principioActivo) {
        String termino = normalizarPrincipioActivo(principioActivo);
        if (termino.isBlank()) {
            return ResultadoInteraccionDto.builder()
                    .disponible(false)
                    .principioActivoConsultado(principioActivo)
                    .mensaje("Este medicamento no tiene un principio activo registrado, así que no se puede consultar.")
                    .build();
        }

        String consulta = "(openfda.generic_name:" + termino + "* OR openfda.substance_name:" + termino + "*)";
        String url = BASE_URL
                + "?search=" + URLEncoder.encode(consulta, StandardCharsets.UTF_8)
                + "&limit=1";

        RestTemplate restTemplate = restTemplateBuilder
                .connectTimeout(Duration.ofSeconds(5))
                .readTimeout(Duration.ofSeconds(5))
                .build();

        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> respuesta = restTemplate.getForObject(url, Map.class);
            return interpretarRespuesta(principioActivo, respuesta);
        } catch (HttpClientErrorException.NotFound ex) {
            return ResultadoInteraccionDto.builder()
                    .disponible(false)
                    .principioActivoConsultado(principioActivo)
                    .mensaje("No se encontró información en la base pública de la FDA para \"" + principioActivo
                            + "\". Puede deberse a que el nombre en español no coincide con el nombre registrado en inglés.")
                    .build();
        } catch (RestClientException ex) {
            log.warn("No se pudo consultar openFDA para el principio activo '{}': {}", principioActivo, ex.getMessage());
            return ResultadoInteraccionDto.builder()
                    .disponible(false)
                    .principioActivoConsultado(principioActivo)
                    .mensaje("El servicio externo de advertencias (FDA) no está disponible en este momento. Intenta de nuevo más tarde.")
                    .build();
        } catch (RuntimeException ex) {
            log.warn("Respuesta inesperada de openFDA para '{}': {}", principioActivo, ex.getMessage());
            return ResultadoInteraccionDto.builder()
                    .disponible(false)
                    .principioActivoConsultado(principioActivo)
                    .mensaje("No se pudo interpretar la respuesta del servicio de advertencias. Intenta de nuevo más tarde.")
                    .build();
        }
    }

    @SuppressWarnings("unchecked")
    private ResultadoInteraccionDto interpretarRespuesta(String principioActivoOriginal, Map<String, Object> respuesta) {
        List<Map<String, Object>> resultados = respuesta != null
                ? (List<Map<String, Object>>) respuesta.get("results")
                : null;

        if (resultados == null || resultados.isEmpty()) {
            return ResultadoInteraccionDto.builder()
                    .disponible(false)
                    .principioActivoConsultado(principioActivoOriginal)
                    .mensaje("No se encontró información en la base pública de la FDA para \"" + principioActivoOriginal + "\".")
                    .build();
        }

        Map<String, Object> primero = resultados.get(0);
        String nombreFda = extraerPrimerNombre(primero);
        List<String> advertencias = extraerListaTexto(primero.get("drug_interactions"));
        if (advertencias.isEmpty()) {
            advertencias = extraerListaTexto(primero.get("warnings"));
        }

        if (advertencias.isEmpty()) {
            return ResultadoInteraccionDto.builder()
                    .disponible(false)
                    .principioActivoConsultado(principioActivoOriginal)
                    .nombreFda(nombreFda)
                    .mensaje("Se encontró el medicamento en la FDA ("
                            + (nombreFda != null ? nombreFda : principioActivoOriginal)
                            + "), pero su ficha no incluye una sección específica de interacciones.")
                    .build();
        }

        return ResultadoInteraccionDto.builder()
                .disponible(true)
                .principioActivoConsultado(principioActivoOriginal)
                .nombreFda(nombreFda)
                .advertencias(advertencias)
                .build();
    }

    @SuppressWarnings("unchecked")
    private String extraerPrimerNombre(Map<String, Object> resultado) {
        Object openfda = resultado.get("openfda");
        if (openfda instanceof Map<?, ?> openfdaMap) {
            Object genericName = openfdaMap.get("generic_name");
            if (genericName instanceof List<?> lista && !lista.isEmpty()) {
                return String.valueOf(lista.get(0));
            }
        }
        return null;
    }

    private List<String> extraerListaTexto(Object valor) {
        List<String> textos = new ArrayList<>();
        if (valor instanceof List<?> lista) {
            for (Object item : lista) {
                if (item != null) {
                    textos.add(String.valueOf(item));
                }
            }
        }
        return textos;
    }

    /**
     * Reduce el principio activo en español a un término de búsqueda aproximado: quita
     * acentos y se queda con la primera palabra (p. ej. "Losartán potásico" -&gt; "losartan").
     * No traduce del español al inglés, por lo que nombres cuya ortografía difiere entre
     * idiomas (p. ej. "metformina" vs. "metformin") pueden no encontrar coincidencia.
     */
    private String normalizarPrincipioActivo(String principioActivo) {
        if (principioActivo == null || principioActivo.isBlank()) {
            return "";
        }
        String sinAcentos = Normalizer.normalize(principioActivo.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        String primerToken = sinAcentos.split("\\s+")[0];
        return primerToken.toLowerCase(Locale.ROOT);
    }
}
