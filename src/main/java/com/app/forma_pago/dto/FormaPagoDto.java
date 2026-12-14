package com.app.forma_pago.dto;

import io.micronaut.serde.annotation.Serdeable;

@Serdeable
public class FormaPagoDto {
    private Long id;
    private String codigo;
    private String nombre;
    private boolean esEfectivo;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public boolean isEsEfectivo() { return esEfectivo; }
    public void setEsEfectivo(boolean esEfectivo) { this.esEfectivo = esEfectivo; }
}
