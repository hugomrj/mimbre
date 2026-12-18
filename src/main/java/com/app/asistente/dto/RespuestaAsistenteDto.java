package com.app.asistente.dto;

import io.micronaut.serde.annotation.Serdeable;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Serdeable
public class RespuestaAsistenteDto {

    private boolean encontrada;
    private String titulo;
    private String texto;
    private String detalle;
    private String montoTexto;
    private String icono;
    private String tipoGrafico = "ninguno";
    private String formatoValor;
    private List<String> etiquetas = new ArrayList<>();
    private List<BigDecimal> valores = new ArrayList<>();
    private List<String> items = new ArrayList<>();
    private String enlace;
    private String enlaceTexto;

    public boolean isEncontrada() { return encontrada; }
    public void setEncontrada(boolean encontrada) { this.encontrada = encontrada; }

    public String getTitulo() { return titulo; }
    public void setTitulo(String titulo) { this.titulo = titulo; }

    public String getTexto() { return texto; }
    public void setTexto(String texto) { this.texto = texto; }

    public String getDetalle() { return detalle; }
    public void setDetalle(String detalle) { this.detalle = detalle; }

    public String getMontoTexto() { return montoTexto; }
    public void setMontoTexto(String montoTexto) { this.montoTexto = montoTexto; }

    public String getIcono() { return icono; }
    public void setIcono(String icono) { this.icono = icono; }

    public String getTipoGrafico() { return tipoGrafico; }
    public void setTipoGrafico(String tipoGrafico) { this.tipoGrafico = tipoGrafico; }

    public String getFormatoValor() { return formatoValor; }
    public void setFormatoValor(String formatoValor) { this.formatoValor = formatoValor; }

    public List<String> getEtiquetas() { return etiquetas; }
    public void setEtiquetas(List<String> etiquetas) { this.etiquetas = etiquetas; }

    public List<BigDecimal> getValores() { return valores; }
    public void setValores(List<BigDecimal> valores) { this.valores = valores; }

    public List<String> getItems() { return items; }
    public void setItems(List<String> items) { this.items = items; }

    public String getEnlace() { return enlace; }
    public void setEnlace(String enlace) { this.enlace = enlace; }

    public String getEnlaceTexto() { return enlaceTexto; }
    public void setEnlaceTexto(String enlaceTexto) { this.enlaceTexto = enlaceTexto; }
}
