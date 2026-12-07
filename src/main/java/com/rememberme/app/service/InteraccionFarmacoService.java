package com.rememberme.app.service;

import com.rememberme.app.dto.InteraccionResultadoDTO;
import com.rememberme.app.entity.Medicamento;
import com.rememberme.app.repository.MedicamentoRepository;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

@Service
public class InteraccionFarmacoService {

    private final MedicamentoRepository medicamentoRepository;

    public InteraccionFarmacoService(MedicamentoRepository medicamentoRepository) {
        this.medicamentoRepository = medicamentoRepository;
    }

    private record ReglaInteraccion(
            String palabraClaveA,
            String palabraClaveB,
            String nivelRiesgo,
            String efectos,
            String recomendacion
    ) {}

    private static final List<ReglaInteraccion> REGLAS = List.of(
            new ReglaInteraccion(
                    "warfarina", "ibuprofeno",
                    "ALTO",
                    "Aumento grave del riesgo de hemorragia gastrointestinal y sangrado sistémico. El ibuprofeno irrita la mucosa gástrica, inhibe la agregación plaquetaria y potencia el efecto anticoagulante de la warfarina.",
                    "Evitar la combinación. Consultar al médico tratante por alternativas analgésicas seguras (como acetaminofén bajo supervisión)."
            ),
            new ReglaInteraccion(
                    "warfarina", "naproxeno",
                    "ALTO",
                    "Riesgo elevado de sangrado severo (hematomas, sangrado digestivo o prolongación crítica del INR) por potenciación del efecto anticoagulante y daño gastroduodenal.",
                    "Contraindicado sin estricta vigilancia médica. No automedicar AINEs en pacientes anticoagulados."
            ),
            new ReglaInteraccion(
                    "warfarina", "aspirina",
                    "ALTO",
                    "Incremento muy alto de hemorragias mayores por doble efecto sobre la coagulación y las plaquetas.",
                    "Solo usar bajo prescripción cardiológica/hematológica explícita y monitoreo estrecho de signos de sangrado."
            ),
            new ReglaInteraccion(
                    "insulina", "metformina",
                    "MODERADO",
                    "Potenciación del efecto hipoglucemiante: puede provocar episodios de hipoglucemia (sudoración fría, temblor, mareo, confusión o pérdida de conciencia) si no se ajusta la dosis o la ingesta de alimentos.",
                    "Combinación terapéutica frecuente, pero requiere monitoreo periódico de glucometría y respetar horarios de comida."
            ),
            new ReglaInteraccion(
                    "losartan", "ibuprofeno",
                    "MODERADO",
                    "Disminución del efecto antihipertensivo del losartán y riesgo de deterioro de la función renal (lesión renal aguda), especialmente en adultos mayores o deshidratados.",
                    "Evitar el uso prolongado de AINEs. Controlar presión arterial y función renal."
            ),
            new ReglaInteraccion(
                    "losartan", "naproxeno",
                    "MODERADO",
                    "Reducción del control de la presión arterial y mayor riesgo de retención de líquidos e insuficiencia renal aguda.",
                    "Consultar antes de administrar. Mantener hidratación adecuada y vigilar cifras tensionales."
            ),
            new ReglaInteraccion(
                    "metformina", "ibuprofeno",
                    "MODERADO",
                    "Si el AINE afecta la función renal, puede disminuir la eliminación de metformina y elevar el riesgo de acidosis láctica (debilidad extrema, dolor muscular, dificultad respiratoria).",
                    "Usar la dosis mínima efectiva por el menor tiempo posible y evitar en pacientes con falla renal."
            ),
            new ReglaInteraccion(
                    "acetaminofen", "warfarina",
                    "BAJO",
                    "En dosis altas o uso continuo por varios días puede elevar ligeramente el INR y aumentar la sensibilidad al anticoagulante.",
                    "Preferible frente a los AINEs, pero debe usarse en dosis bajas y por periodos cortos."
            )
    );

    public InteraccionResultadoDTO evaluarCombinacion(String farmacoA, String farmacoB) {
        String normA = normalizar(farmacoA);
        String normB = normalizar(farmacoB);

        if (normA.isBlank() || normB.isBlank()) {
            return new InteraccionResultadoDTO(
                    farmacoA, farmacoB, "SIN_REGISTRO",
                    "Debes ingresar ambos medicamentos para analizar su combinación.",
                    "Escribe el nombre de los dos fármacos y vuelve a consultar."
            );
        }

        if (normA.equals(normB)) {
            return new InteraccionResultadoDTO(
                    farmacoA, farmacoB, "ALTO",
                    "Duplicidad terapéutica: administrar dos veces el mismo principio activo aumenta el riesgo de sobredosis y toxicidad.",
                    "Verifica la fórmula médica antes de administrar para evitar duplicar la toma."
            );
        }

        for (ReglaInteraccion regla : REGLAS) {
            boolean coincideDirecto = normA.contains(regla.palabraClaveA) && normB.contains(regla.palabraClaveB);
            boolean coincideInverso = normA.contains(regla.palabraClaveB) && normB.contains(regla.palabraClaveA);

            if (coincideDirecto || coincideInverso) {
                return new InteraccionResultadoDTO(
                        farmacoA.trim(),
                        farmacoB.trim(),
                        regla.nivelRiesgo,
                        regla.efectos,
                        regla.recomendacion
                );
            }
        }

        return new InteraccionResultadoDTO(
                farmacoA.trim(),
                farmacoB.trim(),
                "SIN_REGISTRO",
                "No se encontraron alertas críticas registradas en el catálogo local para esta combinación específica.",
                "Esta herramienta es de apoyo informativo y no reemplaza el criterio del médico o químico farmacéutico."
        );
    }

    /**
     * Analiza todos los medicamentos activos de un paciente entre sí.
     * Usa tanto el nombre comercial como el principioActivo de la entidad Medicamento.
     */
    public List<InteraccionResultadoDTO> analizarMedicamentosDePaciente(Long pacienteId) {
        List<Medicamento> activos = medicamentoRepository.findActivosByPacienteId(pacienteId);
        List<InteraccionResultadoDTO> alertas = new ArrayList<>();

        for (int i = 0; i < activos.size(); i++) {
            for (int j = i + 1; j < activos.size(); j++) {
                Medicamento m1 = activos.get(i);
                Medicamento m2 = activos.get(j);

                String texto1 = construirTextoBusqueda(m1);
                String texto2 = construirTextoBusqueda(m2);

                InteraccionResultadoDTO eval = evaluarCombinacion(texto1, texto2);
                if (!"SIN_REGISTRO".equals(eval.getNivelRiesgo())) {
                    alertas.add(new InteraccionResultadoDTO(
                            m1.getNombre(),
                            m2.getNombre(),
                            eval.getNivelRiesgo(),
                            eval.getEfectos(),
                            eval.getRecomendacion()
                    ));
                }
            }
        }
        return alertas;
    }

    private String construirTextoBusqueda(Medicamento m) {
        String nombre = m.getNombre() != null ? m.getNombre() : "";
        String principio = m.getPrincipioActivo() != null ? m.getPrincipioActivo() : "";
        return (nombre + " " + principio).trim();
    }

    private String normalizar(String texto) {
        if (texto == null) return "";
        String sinTildes = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return sinTildes.toLowerCase().trim();
    }
}