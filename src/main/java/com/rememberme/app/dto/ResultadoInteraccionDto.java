package com.rememberme.app.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Resultado de la consulta de advertencias de interacción de un medicamento contra la
 * ficha técnica pública de la FDA (openFDA). No representa una comparación entre dos
 * fármacos específicos: es el texto de advertencias de interacción que la FDA publica
 * para un único principio activo.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ResultadoInteraccionDto {

    /** true si se encontró al menos una advertencia de interacción publicada por la FDA. */
    private boolean disponible;

    /** El texto que el cuidador registró como principio activo (puede no coincidir con el nombre FDA). */
    private String principioActivoConsultado;

    /** El nombre genérico tal como aparece en la ficha técnica de la FDA, si se encontró una coincidencia. */
    private String nombreFda;

    /** Fragmentos de texto de advertencia (en inglés, tal como los publica la FDA). */
    @Builder.Default
    private List<String> advertencias = List.of();

    /** Mensaje informativo para mostrar cuando no hay advertencias disponibles (no es un error del sistema). */
    private String mensaje;
}
