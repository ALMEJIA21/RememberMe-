package com.rememberme.app.controller;

import com.rememberme.app.dto.InteraccionResultadoDTO;
import com.rememberme.app.entity.Medicamento;
import com.rememberme.app.entity.Paciente;
import com.rememberme.app.repository.MedicamentoRepository;
import com.rememberme.app.repository.PacienteRepository;
import com.rememberme.app.service.InteraccionFarmacoService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;

@Controller
public class InteraccionesController {

    private final InteraccionFarmacoService interaccionService;
    private final PacienteRepository pacienteRepository;
    private final MedicamentoRepository medicamentoRepository;

    public InteraccionesController(InteraccionFarmacoService interaccionService,
                                   PacienteRepository pacienteRepository,
                                   MedicamentoRepository medicamentoRepository) {
        this.interaccionService = interaccionService;
        this.pacienteRepository = pacienteRepository;
        this.medicamentoRepository = medicamentoRepository;
    }

    @GetMapping("/interacciones")
    public String verVistaInteracciones(@RequestParam(value = "pacienteId", required = false) Long pacienteId,
                                        Model model) {
        cargarDatosBase(model, pacienteId);
        return "interacciones";
    }

    @PostMapping("/interacciones")
    public String consultarInteraccion(@RequestParam("farmacoA") String farmacoA,
                                       @RequestParam("farmacoB") String farmacoB,
                                       @RequestParam(value = "pacienteId", required = false) Long pacienteId,
                                       Model model) {
        cargarDatosBase(model, pacienteId);
        InteraccionResultadoDTO resultado = interaccionService.evaluarCombinacion(farmacoA, farmacoB);
        model.addAttribute("farmacoA", farmacoA);
        model.addAttribute("farmacoB", farmacoB);
        model.addAttribute("resultado", resultado);
        return "interacciones";
    }

    @GetMapping("/api/interacciones/evaluar")
    @ResponseBody
    public InteraccionResultadoDTO evaluarApi(@RequestParam("farmacoA") String farmacoA,
                                              @RequestParam("farmacoB") String farmacoB) {
        return interaccionService.evaluarCombinacion(farmacoA, farmacoB);
    }

    private void cargarDatosBase(Model model, Long pacienteId) {
        List<Paciente> pacientes = pacienteRepository.findAll();
        model.addAttribute("activeMenu", "interacciones");
        model.addAttribute("pacientes", pacientes);
        model.addAttribute("pacienteSeleccionadoId", pacienteId);

        if (pacienteId != null) {
            List<Medicamento> medicamentosPaciente = medicamentoRepository.findActivosByPacienteId(pacienteId);
            List<InteraccionResultadoDTO> alertasPaciente = interaccionService.analizarMedicamentosDePaciente(pacienteId);
            model.addAttribute("medicamentosPaciente", medicamentosPaciente);
            model.addAttribute("alertasPaciente", alertasPaciente);
        }
    }
}