package com.rememberme.app.service.impl;

import com.rememberme.app.dto.AsignacionCuidadorDto;
import com.rememberme.app.entity.*;
import com.rememberme.app.entity.enums.EstadoToma;
import com.rememberme.app.entity.enums.RolUsuario;
import com.rememberme.app.exception.BusinessRuleException;
import com.rememberme.app.exception.ResourceNotFoundException;
import com.rememberme.app.repository.*;
import com.rememberme.app.service.AdminService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminServiceImpl implements AdminService {

    private static final DateTimeFormatter FORMATO_DIA = DateTimeFormatter.ofPattern("MM-dd");

    private final UsuarioRepository usuarioRepository;
    private final PacienteRepository pacienteRepository;
    private final MedicamentoRepository medicamentoRepository;
    private final RegistroTomaRepository registroTomaRepository;
    private final CuidadorPacienteRepository cuidadorPacienteRepository;
    private final BienestarCuidadorRepository bienestarCuidadorRepository;
    private final ObjectMapper objectMapper;

    /**
     * Serializa una lista de puntos {@code {label, value, color}} a JSON para que
     * {@code /js/charts.js} la lea desde un bloque {@code <script type="application/json">}
     * en la vista, sin exponer ninguna librería externa ni llamada a internet.
     */
    private String aJson(Object datos) {
        try {
            return objectMapper.writeValueAsString(datos);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private List<Map<String, Object>> distribucionPorEstado(long administradas, long omitidas,
                                                             long retrasadas, long pendientes) {
        List<Map<String, Object>> puntos = new ArrayList<>();
        puntos.add(Map.of("label", "Administrado", "value", administradas, "color", "#059669"));
        puntos.add(Map.of("label", "Omitido", "value", omitidas, "color", "#b91c1c"));
        puntos.add(Map.of("label", "Retrasado", "value", retrasadas, "color", "#b45309"));
        puntos.add(Map.of("label", "Pendiente", "value", pendientes, "color", "#64748b"));
        return puntos;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> obtenerMetricasGlobales() {
        LocalDate hoy = LocalDate.now();
        LocalDateTime inicio = hoy.atStartOfDay();
        LocalDateTime fin = hoy.atTime(LocalTime.MAX);

        long totalTomasHoy = registroTomaRepository.countByHoraProgramadaBetween(inicio, fin);
        long administradasHoy = registroTomaRepository.countByEstadoAndHoraProgramadaBetween(
                EstadoToma.ADMINISTRADO, inicio, fin);
        long omitidasHoy = registroTomaRepository.countByEstadoAndHoraProgramadaBetween(
                EstadoToma.OMITIDO, inicio, fin);
        long retrasadasHoy = registroTomaRepository.countByEstadoAndHoraProgramadaBetween(
                EstadoToma.RETRASADO, inicio, fin);
        long pendientesHoy = registroTomaRepository.countByEstadoAndHoraProgramadaBetween(
                EstadoToma.PENDIENTE, inicio, fin);
        int adherenciaGlobal = totalTomasHoy == 0 ? 0 : (int) Math.round((administradasHoy * 100.0) / totalTomasHoy);

        Map<String, Object> metricas = new LinkedHashMap<>();
        metricas.put("totalUsuarios", usuarioRepository.count());
        metricas.put("totalCuidadores", usuarioRepository.countByRol(RolUsuario.ROL_CUIDADOR));
        metricas.put("totalPacientesActivos", pacienteRepository.countByActivoTrue());
        metricas.put("totalMedicamentosActivos", medicamentoRepository.countByActivoTrue());
        metricas.put("totalAltoRiesgo", medicamentoRepository.countByActivoTrueAndEsAltoRiesgoTrue());
        metricas.put("totalTomasHoy", totalTomasHoy);
        metricas.put("administradasHoy", administradasHoy);
        metricas.put("adherenciaGlobal", adherenciaGlobal);
        metricas.put("estadosHoyJson", aJson(
                distribucionPorEstado(administradasHoy, omitidasHoy, retrasadasHoy, pendientesHoy)));
        return metricas;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Usuario> listarDirectorioUsuarios() {
        return usuarioRepository.findAllByOrderByCreadoEnDesc();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Usuario> listarCuidadoresConAlertaDesgaste() {
        LocalDate desde = LocalDate.now().minusDays(6);
        List<BienestarCuidador> registros = bienestarCuidadorRepository.findRecientesConUsuario(desde);

        Map<Long, List<BienestarCuidador>> porCuidador = registros.stream()
                .collect(Collectors.groupingBy(b -> b.getUsuario().getId(), LinkedHashMap::new, Collectors.toList()));

        List<Usuario> enAlerta = new ArrayList<>();
        for (List<BienestarCuidador> lista : porCuidador.values()) {
            if (BienestarServiceImpl.detectarDosDiasConsecutivosEnDesgaste(lista)) {
                enAlerta.add(lista.get(0).getUsuario());
            }
        }
        return enAlerta;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Usuario> listarCuidadores() {
        return usuarioRepository.findByRolOrderByNombreAsc(RolUsuario.ROL_CUIDADOR);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Paciente> listarPacientesActivos() {
        return pacienteRepository.findByActivoTrueOrderByNombreCompletoAsc();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CuidadorPaciente> listarAsignaciones() {
        return cuidadorPacienteRepository.findAllActivosWithDetails();
    }

    @Override
    @Transactional
    public void vincularCuidadorPaciente(AsignacionCuidadorDto dto) {
        Usuario cuidador = usuarioRepository.findById(dto.getCuidadorId())
                .orElseThrow(() -> new ResourceNotFoundException("Cuidador no encontrado."));
        if (cuidador.getRol() != RolUsuario.ROL_CUIDADOR) {
            throw new BusinessRuleException("Solo se pueden vincular usuarios con rol Cuidador.");
        }

        Paciente paciente = pacienteRepository.findByIdAndActivoTrue(dto.getPacienteId())
                .orElseThrow(() -> new ResourceNotFoundException("Paciente no encontrado o inactivo."));

        CuidadorPacienteId id = new CuidadorPacienteId(cuidador.getId(), paciente.getId());
        CuidadorPaciente vinculo = cuidadorPacienteRepository.findById(id)
                .orElse(CuidadorPaciente.builder()
                        .id(id)
                        .cuidador(cuidador)
                        .paciente(paciente)
                        .build());

        vinculo.setEsPrincipal(dto.isEsPrincipal());
        cuidadorPacienteRepository.save(vinculo);
    }

    @Override
    @Transactional
    public void cambiarRolPrincipal(Long cuidadorId, Long pacienteId, boolean esPrincipal) {
        CuidadorPaciente vinculo = cuidadorPacienteRepository
                .findByIdCuidadorIdAndIdPacienteId(cuidadorId, pacienteId)
                .orElseThrow(() -> new ResourceNotFoundException("Asignación no encontrada."));
        vinculo.setEsPrincipal(esPrincipal);
        cuidadorPacienteRepository.save(vinculo);
    }

    @Override
    @Transactional
    public void revocarVinculo(Long cuidadorId, Long pacienteId) {
        CuidadorPacienteId id = new CuidadorPacienteId(cuidadorId, pacienteId);
        if (!cuidadorPacienteRepository.existsById(id)) {
            throw new ResourceNotFoundException("La asignación especificada no existe.");
        }
        cuidadorPacienteRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> generarReporteTomas(Long pacienteId, EstadoToma estado, LocalDate desde, LocalDate hasta) {
        LocalDate hoy = LocalDate.now();
        LocalDate fechaDesde = desde != null ? desde : hoy.minusDays(30);
        LocalDate fechaHasta = hasta != null ? hasta : hoy;
        if (fechaHasta.isBefore(fechaDesde)) {
            LocalDate intercambio = fechaDesde;
            fechaDesde = fechaHasta;
            fechaHasta = intercambio;
        }

        LocalDateTime inicio = fechaDesde.atStartOfDay();
        LocalDateTime fin = fechaHasta.atTime(LocalTime.MAX);

        List<RegistroToma> tomas = registroTomaRepository.buscarParaReporte(pacienteId, estado, inicio, fin);

        long administradas = tomas.stream().filter(t -> t.getEstado() == EstadoToma.ADMINISTRADO).count();
        long omitidas = tomas.stream().filter(t -> t.getEstado() == EstadoToma.OMITIDO).count();
        long retrasadas = tomas.stream().filter(t -> t.getEstado() == EstadoToma.RETRASADO).count();
        long pendientes = tomas.stream().filter(t -> t.getEstado() == EstadoToma.PENDIENTE).count();
        int adherencia = tomas.isEmpty() ? 0 : (int) Math.round((administradas * 100.0) / tomas.size());

        Map<String, Object> reporte = new LinkedHashMap<>();
        reporte.put("tomas", tomas);
        reporte.put("total", tomas.size());
        reporte.put("administradas", administradas);
        reporte.put("omitidas", omitidas);
        reporte.put("retrasadas", retrasadas);
        reporte.put("pendientes", pendientes);
        reporte.put("adherencia", adherencia);
        reporte.put("desde", fechaDesde);
        reporte.put("hasta", fechaHasta);
        reporte.put("estadosJson", aJson(distribucionPorEstado(administradas, omitidas, retrasadas, pendientes)));
        reporte.put("serieDiariaJson", aJson(construirSerieDiaria(tomas)));
        return reporte;
    }

    /**
     * Agrupa las tomas ya filtradas por día calendario (según su hora programada) para
     * alimentar la gráfica de tendencia de adherencia del reporte. Se calcula en memoria
     * sobre la lista ya traída por {@code buscarParaReporte}, sin una consulta adicional.
     * Para no generar una gráfica ilegible en rangos muy amplios, se limita a los últimos 60 días.
     */
    private List<Map<String, Object>> construirSerieDiaria(List<RegistroToma> tomas) {
        Map<LocalDate, long[]> porDia = new TreeMap<>();
        for (RegistroToma t : tomas) {
            LocalDate dia = t.getHoraProgramada().toLocalDate();
            long[] contadores = porDia.computeIfAbsent(dia, d -> new long[2]); // [administradas, total]
            contadores[1]++;
            if (t.getEstado() == EstadoToma.ADMINISTRADO) {
                contadores[0]++;
            }
        }

        List<LocalDate> dias = new ArrayList<>(porDia.keySet());
        if (dias.size() > 60) {
            dias = dias.subList(dias.size() - 60, dias.size());
        }

        List<Map<String, Object>> serie = new ArrayList<>();
        for (LocalDate dia : dias) {
            long[] contadores = porDia.get(dia);
            serie.add(Map.of(
                    "fecha", dia.format(FORMATO_DIA),
                    "administradas", contadores[0],
                    "total", contadores[1]
            ));
        }
        return serie;
    }
}