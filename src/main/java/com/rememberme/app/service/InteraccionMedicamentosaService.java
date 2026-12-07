package com.rememberme.app.service;

import com.rememberme.app.dto.ResultadoInteraccionDto;

public interface InteraccionMedicamentosaService {

    /**
     * Consulta la base pública de fichas técnicas de la FDA (openFDA) buscando el principio
     * activo indicado y devuelve el texto de advertencias de interacción publicado, si existe.
     * <p>
     * Nunca lanza una excepción por falta de datos o por una falla del servicio externo: en
     * ambos casos devuelve un {@link ResultadoInteraccionDto} con {@code disponible = false}
     * y un mensaje explicativo, para que la vista siempre pueda renderizarse con normalidad.
     */
    ResultadoInteraccionDto consultarAdvertencias(String principioActivo);
}
