package com.rememberme.app.service;

import com.rememberme.app.dto.MedicamentoDto;
import com.rememberme.app.entity.Medicamento;

import java.util.List;

public interface MedicamentoService {

    List<Medicamento> listarActivosPorCuidador(Long cuidadorId);

    List<Medicamento> listarActivosPorPaciente(Long pacienteId);

    /**
     * Obtiene un medicamento activo verificando que el cuidador esté vinculado al paciente
     * dueño del medicamento. Pensado para pantallas de solo lectura (p. ej. la consulta de
     * advertencias de interacción) que no deben modificar el registro.
     */
    Medicamento obtenerMedicamentoParaCuidador(Long medicamentoId, Long cuidadorId);

    Medicamento crearMedicamento(MedicamentoDto dto, Long cuidadorId);

    /**
     * Actualiza los datos clínicos de un medicamento ya existente.
     * No permite reasignar el paciente ni modificar la fecha/hora de inicio del tratamiento,
     * ya que esos campos están ligados a la generación histórica de tomas ({@code registro_tomas}).
     */
    Medicamento actualizarMedicamento(Long medicamentoId, MedicamentoDto dto, Long cuidadorId);

    void desactivarMedicamento(Long medicamentoId, Long cuidadorId);
}