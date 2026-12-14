package com.app.dashboard.dto;

import io.micronaut.serde.annotation.Serdeable;

import java.math.BigDecimal;

@Serdeable
public class ProductoReposicionDto {

    private Long productoId;
    private String nombre;
    private String sku;
    private Integer stock;
    private Integer stockMinimo;
    private BigDecimal promedioDiario;
    private BigDecimal diasCobertura;

    public Long getProductoId() { return productoId; }
    public void setProductoId(Long productoId) { this.productoId = productoId; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public String getSku() { return sku; }
    public void setSku(String sku) { this.sku = sku; }

    public Integer getStock() { return stock; }
    public void setStock(Integer stock) { this.stock = stock; }

    public Integer getStockMinimo() { return stockMinimo; }
    public void setStockMinimo(Integer stockMinimo) { this.stockMinimo = stockMinimo; }

    public BigDecimal getPromedioDiario() { return promedioDiario; }
    public void setPromedioDiario(BigDecimal promedioDiario) { this.promedioDiario = promedioDiario; }

    public BigDecimal getDiasCobertura() { return diasCobertura; }
    public void setDiasCobertura(BigDecimal diasCobertura) { this.diasCobertura = diasCobertura; }
}
