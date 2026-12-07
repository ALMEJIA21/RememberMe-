package com.rememberme.app.dto;

public class InteraccionResultadoDTO {

    private String farmacoA;
    private String farmacoB;
    private String nivelRiesgo; // ALTO, MODERADO, BAJO, SIN_REGISTRO
    private String efectos;
    private String recomendacion;

    public InteraccionResultadoDTO(String farmacoA, String farmacoB, String nivelRiesgo,
                                   String efectos, String recomendacion) {
        this.farmacoA = farmacoA;
        this.farmacoB = farmacoB;
        this.nivelRiesgo = nivelRiesgo;
        this.efectos = efectos;
        this.recomendacion = recomendacion;
    }

    public String getFarmacoA() { return farmacoA; }
    public String getFarmacoB() { return farmacoB; }
    public String getNivelRiesgo() { return nivelRiesgo; }
    public String getEfectos() { return efectos; }
    public String getRecomendacion() { return recomendacion; }
}