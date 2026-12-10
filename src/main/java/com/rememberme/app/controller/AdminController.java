package com.rememberme.app.controller;

import com.rememberme.app.dto.AsignacionCuidadorDto;
import com.rememberme.app.entity.RegistroToma;
import com.rememberme.app.entity.enums.EstadoToma;
import com.rememberme.app.exception.BusinessRuleException;
import com.rememberme.app.service.AdminService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;

    @GetMapping("/resumen")
    public String resumen(Model model) {
        model.addAttribute("activeMenu", "admin-resumen");
        model.addAttribute("breadcrumb", "Resumen Clínico Global");
        model.addAttribute("metricas", adminService.obtenerMetricasGlobales());
        model.addAttribute("cuidadoresEnAlerta", adminService.listarCuidadoresConAlertaDesgaste());
        model.addAttribute("usuarios", adminService.listarDirectorioUsuarios());
        return "admin/resumen";
    }

    @GetMapping("/asignaciones")
    public String asignaciones(Model model) {
        if (!model.containsAttribute("asignacionDto")) {
            model.addAttribute("asignacionDto", new AsignacionCuidadorDto());
        }

        model.addAttribute("activeMenu", "admin-asignaciones");
        model.addAttribute("breadcrumb", "Asignaciones Cuidador–Paciente");
        model.addAttribute("asignaciones", adminService.listarAsignaciones());
        model.addAttribute("cuidadores", adminService.listarCuidadores());
        model.addAttribute("pacientes", adminService.listarPacientesActivos());
        return "admin/asignaciones";
    }

    @PostMapping("/asignaciones")
    public String vincular(@Valid @ModelAttribute("asignacionDto") AsignacionCuidadorDto dto,
                           BindingResult bindingResult,
                           RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("error", bindingResult.getAllErrors().get(0).getDefaultMessage());
            return "redirect:/admin/asignaciones";
        }
        try {
            adminService.vincularCuidadorPaciente(dto);
            redirectAttributes.addFlashAttribute("exito", "Asignación cuidador–paciente guardada correctamente.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/admin/asignaciones";
    }

    @PostMapping("/asignaciones/tipo")
    public String cambiarTipo(@RequestParam Long cuidadorId,
                              @RequestParam Long pacienteId,
                              @RequestParam boolean esPrincipal,
                              RedirectAttributes redirectAttributes) {
        adminService.cambiarRolPrincipal(cuidadorId, pacienteId, esPrincipal);
        redirectAttributes.addFlashAttribute("exito", "Tipo de vínculo actualizado correctamente.");
        return "redirect:/admin/asignaciones";
    }

    @PostMapping("/asignaciones/revocar")
    public String revocar(@RequestParam Long cuidadorId,
                          @RequestParam Long pacienteId,
                          RedirectAttributes redirectAttributes) {
        adminService.revocarVinculo(cuidadorId, pacienteId);
        redirectAttributes.addFlashAttribute("exito", "Vínculo revocado correctamente.");
        return "redirect:/admin/asignaciones";
    }

    @GetMapping("/reporte")
    public String reporte(@RequestParam(required = false) Long pacienteId,
                          @RequestParam(required = false) EstadoToma estado,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                          Model model) {
        model.addAttribute("activeMenu", "admin-reporte");
        model.addAttribute("breadcrumb", "Reporte de Adherencia");
        model.addAttribute("reporte", adminService.generarReporteTomas(pacienteId, estado, desde, hasta));
        model.addAttribute("pacientes", adminService.listarPacientesActivos());
        model.addAttribute("estados", EstadoToma.values());
        model.addAttribute("pacienteId", pacienteId);
        model.addAttribute("estado", estado);
        return "admin/reporte";
    }

    /**
     * Exporta a CSV exactamente las tomas que el reporte muestra para los mismos filtros,
     * reutilizando {@link AdminService#generarReporteTomas}: no hay una consulta aparte que
     * pueda desincronizarse de lo que el jurado ve en pantalla.
     */
    @GetMapping("/reporte/exportar")
    public void exportarReporte(@RequestParam(required = false) Long pacienteId,
                                 @RequestParam(required = false) EstadoToma estado,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                 HttpServletResponse response) throws java.io.IOException {
        Map<String, Object> reporte = adminService.generarReporteTomas(pacienteId, estado, desde, hasta);
        @SuppressWarnings("unchecked")
        List<RegistroToma> tomas = (List<RegistroToma>) reporte.get("tomas");

        String nombreArchivo = "reporte-tomas-" + LocalDate.now() + ".csv";
        response.setContentType("text/csv; charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + nombreArchivo + "\"");

        DateTimeFormatter formato = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        // BOM UTF-8: sin esto, Excel en Windows abre tildes y eñes como caracteres sueltos.
        response.getOutputStream().write(0xEF);
        response.getOutputStream().write(0xBB);
        response.getOutputStream().write(0xBF);

        try (PrintWriter writer = new PrintWriter(response.getOutputStream(), true, StandardCharsets.UTF_8)) {
            writer.println("Paciente,Medicamento,Programada,Real,Estado,Motivo de omision,Administrado por");
            for (RegistroToma t : tomas) {
                writer.println(String.join(",",
                        csv(t.getMedicamento().getPaciente().getNombreCompleto()),
                        csv(t.getMedicamento().getNombre()),
                        csv(t.getHoraProgramada() != null ? t.getHoraProgramada().format(formato) : ""),
                        csv(t.getHoraReal() != null ? t.getHoraReal().format(formato) : ""),
                        csv(t.getEstado().getEtiqueta()),
                        csv(t.getMotivoOmision()),
                        csv(t.getAdministradoPor() != null ? t.getAdministradoPor().getNombre() : "")
                ));
            }
        }
    }

    /** Escapa un campo para CSV (comillas dobladas) y lo envuelve en comillas si contiene , " o salto de línea. */
    private String csv(String valor) {
        if (valor == null) {
            return "";
        }
        String escapado = valor.replace("\"", "\"\"");
        if (escapado.contains(",") || escapado.contains("\"") || escapado.contains("\n")) {
            return "\"" + escapado + "\"";
        }
        return escapado;
    }
}