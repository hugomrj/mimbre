package com.app.alerta.dto;

import com.app.utils.FormatoNumero;
import io.micronaut.serde.annotation.Serdeable;

import java.math.BigDecimal;

@Serdeable
public class ProductoAlertaDto {

    private Long productoId;
    private String nombre;
    private String sku;
    private Integer stock;
    private BigDecimal costoActual;
    private BigDecimal precioVenta;
    private BigDecimal valorStock;
    private String ultimaVenta;

    public Long getProductoId() { return productoId; }
    public void setProductoId(Long productoId) { this.productoId = productoId; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public String getSku() { return sku; }
    public void setSku(String sku) { this.sku = sku; }

    public Integer getStock() { return stock; }
    public void setStock(Integer stock) { this.stock = stock; }

    public BigDecimal getCostoActual() { return costoActual; }
    public void setCostoActual(BigDecimal costoActual) { this.costoActual = costoActual; }

    public BigDecimal getPrecioVenta() { return precioVenta; }
    public void setPrecioVenta(BigDecimal precioVenta) { this.precioVenta = precioVenta; }

    public BigDecimal getValorStock() { return valorStock; }
    public void setValorStock(BigDecimal valorStock) { this.valorStock = valorStock; }

    public String getUltimaVenta() { return ultimaVenta; }
    public void setUltimaVenta(String ultimaVenta) { this.ultimaVenta = ultimaVenta; }

    public String getCostoActualTexto() { return FormatoNumero.miles(costoActual); }

    public String getPrecioVentaTexto() { return FormatoNumero.miles(precioVenta); }

    public String getValorStockTexto() { return FormatoNumero.miles(valorStock); }
}
