package com.app.alerta.dto;

import com.app.utils.FormatoNumero;
import io.micronaut.serde.annotation.Serdeable;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Serdeable
public class AlertasDto {

    private List<ProductoAlertaDto> productosSinCosto = new ArrayList<>();
    private List<ProductoAlertaDto> productosSinMovimiento = new ArrayList<>();
    private BigDecimal valorStockDormido = BigDecimal.ZERO;
    private Integer totalAlertas = 0;

    public List<ProductoAlertaDto> getProductosSinCosto() { return productosSinCosto; }
    public void setProductosSinCosto(List<ProductoAlertaDto> productosSinCosto) { this.productosSinCosto = productosSinCosto; }

    public List<ProductoAlertaDto> getProductosSinMovimiento() { return productosSinMovimiento; }
    public void setProductosSinMovimiento(List<ProductoAlertaDto> productosSinMovimiento) { this.productosSinMovimiento = productosSinMovimiento; }

    public BigDecimal getValorStockDormido() { return valorStockDormido; }
    public void setValorStockDormido(BigDecimal valorStockDormido) { this.valorStockDormido = valorStockDormido; }

    public Integer getTotalAlertas() { return totalAlertas; }
    public void setTotalAlertas(Integer totalAlertas) { this.totalAlertas = totalAlertas; }

    public String getValorStockDormidoTexto() { return FormatoNumero.miles(valorStockDormido); }
}
