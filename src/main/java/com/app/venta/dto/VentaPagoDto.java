package com.app.venta.dto;

import com.app.utils.FormatoNumero;
import io.micronaut.serde.annotation.Serdeable;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Serdeable
public class VentaPagoDto {

    private Long id;
    private Long ventaId;

    @NotNull(message = "La forma de pago es obligatoria")
    private Long formaPagoId;

    private String formaPagoNombre;
    private String formaPagoCodigo;
    private boolean esEfectivo;

    @NotNull(message = "El monto del pago es obligatorio")
    @DecimalMin(value = "0.01", message = "El monto del pago debe ser mayor a cero")
    private BigDecimal monto;

    @DecimalMin(value = "0.0", message = "El efectivo recibido no puede ser negativo")
    private BigDecimal montoRecibido;

    @Size(max = 255, message = "La referencia no puede superar los 255 caracteres")
    private String referencia;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getVentaId() { return ventaId; }
    public void setVentaId(Long ventaId) { this.ventaId = ventaId; }

    public Long getFormaPagoId() { return formaPagoId; }
    public void setFormaPagoId(Long formaPagoId) { this.formaPagoId = formaPagoId; }

    public String getFormaPagoNombre() { return formaPagoNombre; }
    public void setFormaPagoNombre(String formaPagoNombre) { this.formaPagoNombre = formaPagoNombre; }

    public String getFormaPagoCodigo() { return formaPagoCodigo; }
    public void setFormaPagoCodigo(String formaPagoCodigo) { this.formaPagoCodigo = formaPagoCodigo; }

    public boolean isEsEfectivo() { return esEfectivo; }
    public void setEsEfectivo(boolean esEfectivo) { this.esEfectivo = esEfectivo; }

    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }

    public BigDecimal getMontoRecibido() { return montoRecibido; }
    public void setMontoRecibido(BigDecimal montoRecibido) { this.montoRecibido = montoRecibido; }

    public String getReferencia() { return referencia; }
    public void setReferencia(String referencia) { this.referencia = referencia; }

    public BigDecimal getVuelto() {
        if (!esEfectivo || monto == null || montoRecibido == null) {
            return BigDecimal.ZERO;
        }
        return montoRecibido.subtract(monto);
    }

    public String getMontoMiles() { return FormatoNumero.miles(monto); }
    public String getMontoRecibidoMiles() { return FormatoNumero.miles(montoRecibido); }
    public String getVueltoMiles() { return FormatoNumero.miles(getVuelto()); }
}
